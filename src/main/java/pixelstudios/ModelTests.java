package pixelstudios;

import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** The Test button. */
final class ModelTests {
    // ------------------------------------------------------------ testing an entry: a tiny sample for its role
    static Api.Resp test(String id, Map<String, Object> body) {
        synchronized (LocalModels.JOB) { return testNow(id, body); }
    }

    private static Api.Resp testNow(String id, Map<String, Object> body) {
        Map<String, Object> e = ModelRunner.entry(id);
        if (e == null) return Api.Resp.err(404, "No such entry.");
        String bad = ModelRunner.ensure(id);
        if (bad != null) return Api.Resp.err(502, bad);
        ModelRunner.setStatus(id, "busy", null);
        long t0 = System.currentTimeMillis();
        Map<String, Object> res;
        try {
            Files.createDirectories(LocalModels.testsDir());
            res = switch (U.str(e, "type").equals("page") ? "page" : U.str(e, "role")) {
                case "voice" -> testVoice(e, body);
                case "timing" -> testTiming(e, body);
                case "render" -> testRender(e);
                case "cutout" -> testCutout(e);
                default -> U.obj("ok", true, "message", "It answers " + (U.str(e, "type").equals("page") ? U.str(e, "page_path") : U.str(e, "health")) + ".");
            };
        } catch (Exception ex) {
            res = U.obj("ok", false, "message", ex.getMessage() == null ? ex.toString() : ex.getMessage());
        }
        res.put("ms", System.currentTimeMillis() - t0);
        res.put("at", U.stamp());
        LocalModels.LAST_TEST.put(id, res);
        ModelRunner.used(id);
        ModelRunner.setStatus(id, "running", U.truthy(res, "ok") ? null : U.str(res, "message"));
        return U.truthy(res, "ok") ? Api.Resp.ok(res) : Api.Resp.err(502, "The test didn't work: " + U.str(res, "message"));
    }

    private static HttpResponse<byte[]> post(Map<String, Object> e, String path, byte[] data, String type, Map<String, String> headers, int timeout) throws IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(LocalModels.base(e) + path)).timeout(Duration.ofSeconds(timeout)).header("Content-Type", type).POST(HttpRequest.BodyPublishers.ofByteArray(data));
        headers.forEach(b::header);
        return LocalModels.CLIENT.send(b.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    /** (2026-12-08) post, broken off (null) as soon as stop says so: the host then stops its work (the renderer kills its job). */
    static HttpResponse<byte[]> postStoppable(Map<String, Object> e, String path, byte[] data, int timeout, java.util.function.BooleanSupplier stop) throws IOException, InterruptedException {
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
    static byte[] callRole(String id, String role, String path, byte[] data, String type, int timeout) throws IOException, InterruptedException {
        Map<String, Object> e = ModelRunner.entry(id);
        if (e == null || !role.equals(U.str(e, "role"))) throw new IllegalArgumentException("That isn't a locally hosted " + role + " model.");
        synchronized (LocalModels.JOB) {
            String bad = ModelRunner.ensure(id);
            if (bad != null) throw new IOException(bad);
            ModelRunner.setStatus(id, "busy", null);
            try {
                HttpResponse<byte[]> r = post(e, path, data, type, Map.of(), timeout);
                ModelRunner.used(id);
                if (r.statusCode() != 200) throw new IOException(U.str(e, "name") + ": " + errorText(r));
                return r.body();
            } finally {
                ModelRunner.setStatus(id, "running", null);
            }
        }
    }

    static String errorText(HttpResponse<byte[]> r) { String t = new String(r.body(), StandardCharsets.UTF_8); return "it answered " + r.statusCode() + (t.isBlank() ? "" : ": " + t.substring(0, Math.min(300, t.length()))); }

    static Map<String, Object> testVoice(Map<String, Object> e, Map<String, Object> body) throws IOException, InterruptedException {
        List<Object> langs = U.list(e.get("languages"));
        String lang = U.truthy(body, "language") ? U.str(body, "language") : langs.contains("hinglish") ? "hinglish" : langs.contains("hi") ? "hi" : "en";
        String text = U.truthy(body, "text") ? U.str(body, "text") : switch (lang) {
            case "hi" -> "नमस्ते! यह Pixel Studios की आवाज़ की जाँच है।";
            case "hinglish" -> "नमस्ते! This is Pixel Studios, आवाज़ की जाँच.";
            default -> "Hello! This is a voice test from Pixel Studios.";
        };
        String voice = U.truthy(body, "voice") ? U.str(body, "voice") : U.list(e.get("voices")).isEmpty() ? "" : String.valueOf(U.list(e.get("voices")).get(0));
        byte[] req = Json.write(U.obj("text", text, "language", lang, "voice", voice, "speed", 1.0)).getBytes(StandardCharsets.UTF_8);
        HttpResponse<byte[]> r = post(e, "/speak", req, "application/json", Map.of(), 300);
        if (r.statusCode() != 200) return U.obj("ok", false, "message", "/speak: " + errorText(r));
        String ct = r.headers().firstValue("Content-Type").orElse("audio/wav").toLowerCase(Locale.ROOT);
        String ext = ct.contains("mpeg") || ct.contains("mp3") ? ".mp3" : ct.contains("ogg") ? ".ogg" : ".wav";
        Path f = LocalModels.testsDir().resolve(U.str(e, "id") + "-voice" + ext);
        Files.write(f, r.body());
        double d = Media.duration(f);
        if (d <= 0) return U.obj("ok", false, "message", "/speak sent something that isn't audio (" + r.body().length + " bytes, " + ct + ").");
        return U.obj("ok", true, "kind", "audio", "file", Store.udRel(f), "duration", U.round3(d), "text", text, "language", lang, "voice", voice,
                "message", "Spoke " + U.round3(d) + " s of " + lang + (voice.isEmpty() ? "" : " with " + voice) + ".");
    }

    static Map<String, Object> testTiming(Map<String, Object> e, Map<String, Object> body) throws IOException, InterruptedException {
        Path sample = Config.DEFAULTS.resolve("local-model-samples").resolve("hello.wav");
        HttpResponse<byte[]> r = post(e, "/timings", Files.readAllBytes(sample), "audio/wav", Map.of("X-Language", "en"), 300);
        if (r.statusCode() != 200) return U.obj("ok", false, "message", "/timings: " + errorText(r));
        Object v = Json.parse(new String(r.body(), StandardCharsets.UTF_8));
        List<Object> words = U.list(U.map(v).get("words"));
        if (words.isEmpty()) return U.obj("ok", false, "message", "/timings answered with no words.");
        for (Object o : words) { Map<String, Object> w = U.map(o); if (!(w.get("start") instanceof Number) || !(w.get("end") instanceof Number)) return U.obj("ok", false, "message", "/timings: each word needs start and end in seconds."); }
        return U.obj("ok", true, "kind", "words", "words", words.subList(0, Math.min(words.size(), 40)), "text", U.str(U.map(v), "text"),
                "message", "Found " + words.size() + " words in the sample (\"Hello from Pixel Studios…\").");
    }

    /** A cut-out host's Test: the sample picture (a drawn apple on a soft background) sent to POST /cutout; a PNG with
     *  a see-through background must come back. */
    static Map<String, Object> testCutout(Map<String, Object> e) throws IOException, InterruptedException {
        byte[] pic = Files.readAllBytes(Config.DEFAULTS.resolve("local-model-samples").resolve("cutout-sample.jpg"));
        HttpResponse<byte[]> r = post(e, "/cutout", pic, "image/jpeg", Map.of(), 120);
        if (r.statusCode() != 200) return U.obj("ok", false, "message", "/cutout: " + errorText(r));
        Path f = LocalModels.testsDir().resolve(U.str(e, "id") + "-cutout.png");
        Files.write(f, r.body());
        Boolean bare = Transparency.ofBytes(r.body());
        if (!Boolean.TRUE.equals(bare)) return U.obj("ok", false, "kind", "image", "file", Store.udRel(f), "message", "/cutout answered, but what came back " + (bare == null ? "isn't a picture" : "still has its background") + ".");
        return U.obj("ok", true, "kind", "image", "file", Store.udRel(f), "message", "Cut the sample apple out of its background (a see-through PNG).");
    }

    static Map<String, Object> testRender(Map<String, Object> e) throws IOException, InterruptedException {
        String html = Files.readString(Config.DEFAULTS.resolve("local-model-samples").resolve("scene.html"));
        byte[] req = Json.write(U.obj("html", html, "width", 540L, "height", 960L, "fps", 24L, "duration", 2L)).getBytes(StandardCharsets.UTF_8);
        HttpResponse<byte[]> r = post(e, "/render", req, "application/json", Map.of(), 600);
        if (r.statusCode() != 200) return U.obj("ok", false, "message", "/render: " + errorText(r));
        Path f = LocalModels.testsDir().resolve(U.str(e, "id") + "-render.mp4");
        Files.write(f, r.body());
        double d = Media.duration(f);
        if (d <= 0) return U.obj("ok", false, "message", "/render sent something that isn't a video (" + r.body().length + " bytes).");
        return U.obj("ok", true, "kind", "video", "file", Store.udRel(f), "duration", U.round3(d), "message", "Rendered a " + U.round3(d) + " s sample scene.");
    }
}
