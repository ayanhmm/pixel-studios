package pixelstudios.addons.localmodels.service;

import pixelstudios.ai.Embedders;
import pixelstudios.ai.Models;
import pixelstudios.ai.api.AiKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.UserData;
import pixelstudios.util.Probe;
import pixelstudios.http.Response;
import pixelstudios.catalog.Transparency;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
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
    public static Response test(String id, Map<String, Object> body) {
        synchronized (LocalModels.JOB) { return testNow(id, body); }
    }

    private static Response testNow(String id, Map<String, Object> body) {
        Map<String, Object> e = ModelRunner.entry(id);
        if (e == null) return Response.err(404, "No such entry.");
        String bad = ModelRunner.ensure(id);
        if (bad != null) return Response.err(502, bad);
        ModelRunner.setStatus(id, "busy", null);
        long t0 = System.currentTimeMillis();
        Map<String, Object> res;
        try {
            Files.createDirectories(LocalModels.testsDir());
            res = switch (Util.str(e, Keys.TYPE).equals("page") ? "page" : Util.str(e, Keys.ROLE)) {
                case "voice" -> testVoice(e, body);
                case "timing" -> testTiming(e, body);
                case "render" -> testRender(e);
                case "cutout" -> testCutout(e);
                case "score" -> testScore(e);
                case "embedder" -> Embedders.test(id);
                default -> Util.obj(Keys.OK, true, Keys.MESSAGE, "It answers " + (Util.str(e, Keys.TYPE).equals("page") ? Util.str(e, AiKeys.PAGE_PATH) : Util.str(e, AiKeys.HEALTH)) + ".");
            };
        } catch (Exception ex) {
            res = Util.obj(Keys.OK, false, Keys.MESSAGE, ex.getMessage() == null ? ex.toString() : ex.getMessage());
        }
        res.put(Keys.MS, System.currentTimeMillis() - t0);
        res.put(Keys.AT, Util.stamp());
        LocalModels.LAST_TEST.put(id, res);
        ModelRunner.used(id);
        ModelRunner.setStatus(id, "running", Util.truthy(res, Keys.OK) ? null : Util.str(res, Keys.MESSAGE));
        return Util.truthy(res, Keys.OK) ? Response.ok(res) : Response.err(502, "The test didn't work: " + Util.str(res, Keys.MESSAGE));
    }

    @SuppressWarnings("try")
    public static HttpResponse<byte[]> post(Map<String, Object> e, String path, byte[] data, String type, Map<String, String> headers, int timeout) throws IOException, InterruptedException {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(LocalModels.base(e) + path)).timeout(Duration.ofSeconds(timeout)).header("Content-Type", type).POST(HttpRequest.BodyPublishers.ofByteArray(data));
        headers.forEach(b::header);
        try (var asking = ModelRunner.asking(Util.str(e, Keys.ID))) { return LocalModels.CLIENT.send(b.build(), HttpResponse.BodyHandlers.ofByteArray()); }
    }

    /** (2026-12-08) post, broken off (null) as soon as stop says so: the host then stops its work (the renderer kills its job). */
    @SuppressWarnings("try")
    public static HttpResponse<byte[]> postStoppable(Map<String, Object> e, String path, byte[] data, String type, int timeout, java.util.function.BooleanSupplier stop) throws IOException, InterruptedException {
        HttpRequest rq = HttpRequest.newBuilder(URI.create(LocalModels.base(e) + path)).timeout(Duration.ofSeconds(timeout)).header("Content-Type", type).POST(HttpRequest.BodyPublishers.ofByteArray(data)).build();
        var f = LocalModels.CLIENT.sendAsync(rq, HttpResponse.BodyHandlers.ofByteArray());
        try (var asking = ModelRunner.asking(Util.str(e, Keys.ID))) { while (true) {
            try { return f.get(300, java.util.concurrent.TimeUnit.MILLISECONDS); }
            catch (java.util.concurrent.TimeoutException te) { if (stop.getAsBoolean()) { f.cancel(true); return null; } }
            catch (java.util.concurrent.ExecutionException ee) { throw ee.getCause() instanceof IOException io ? io : new IOException(String.valueOf(ee.getCause())); }
        } }
    }

    private static String errorText(HttpResponse<byte[]> r) { return Models.errorText(r); }

    static Map<String, Object> testVoice(Map<String, Object> e, Map<String, Object> body) throws IOException, InterruptedException {
        List<Object> langs = Util.list(e.get(AiKeys.LANGUAGES));
        String lang = Util.truthy(body, Keys.LANGUAGE) ? Util.str(body, Keys.LANGUAGE) : langs.contains("hinglish") ? "hinglish" : langs.contains("hi") ? "hi" : "en";
        String text = Util.truthy(body, Keys.TEXT) ? Util.str(body, Keys.TEXT) : switch (lang) {
            case "hi" -> "नमस्ते! यह Pixel Studios की आवाज़ की जाँच है।";
            case "hinglish" -> "नमस्ते! This is Pixel Studios, आवाज़ की जाँच.";
            default -> "Hello! This is a voice test from Pixel Studios.";
        };
        String voice = Util.truthy(body, Keys.VOICE) ? Util.str(body, Keys.VOICE) : Util.list(e.get(Keys.VOICES)).isEmpty() ? "" : String.valueOf(Util.list(e.get(Keys.VOICES)).get(0));
        Map<String, Object> ask = Util.obj(Keys.TEXT, text, Keys.LANGUAGE, lang, Keys.VOICE, voice, Keys.SPEED, 1.0);
        Map<String, Object> acting = Util.map(e.get(Keys.ACTING));   // (2026-12-29) a model that acts: the test asks it to
        if (acting.get(Keys.VOICE_SAMPLE) == Boolean.TRUE)
            return Util.obj(Keys.OK, false, Keys.MESSAGE, "This model speaks in a voice copied from a sample, so it can't be tested here: give a project voice card a voice sample of your own voice, then make a scene's voice with it.");
        if (acting.get(Keys.DIRECTIONS) == Boolean.TRUE) ask.put(Keys.DIRECTION, "Say it warmly and clearly.");
        if (acting.get(Keys.SEED) == Boolean.TRUE) ask.put(Keys.SEED, 1);
        byte[] req = Json.write(ask).getBytes(StandardCharsets.UTF_8);
        HttpResponse<byte[]> r = post(e, "/speak", req, "application/json", Map.of(), 300);
        if (r.statusCode() != 200) return Util.obj(Keys.OK, false, Keys.MESSAGE, "/speak: " + errorText(r));
        String ct = r.headers().firstValue("Content-Type").orElse("audio/wav").toLowerCase(Locale.ROOT);
        String ext = ct.contains("mpeg") || ct.contains("mp3") ? ".mp3" : ct.contains("ogg") ? ".ogg" : ".wav";
        Path f = LocalModels.testsDir().resolve(Util.str(e, Keys.ID) + "-voice" + ext);
        Files.write(f, r.body());
        double d = Probe.duration(f);
        if (d <= 0) return Util.obj(Keys.OK, false, Keys.MESSAGE, "/speak sent something that isn't audio (" + r.body().length + " bytes, " + ct + ").");
        return Util.obj(Keys.OK, true, Keys.KIND, "audio", Keys.FILE, UserData.relative(f), Keys.DURATION, Util.round3(d), Keys.TEXT, text, Keys.LANGUAGE, lang, Keys.VOICE, voice,
                Keys.MESSAGE, "Spoke " + Util.round3(d) + " s of " + lang + (voice.isEmpty() ? "" : " with " + voice) + ".");
    }

    static Map<String, Object> testTiming(Map<String, Object> e, Map<String, Object> body) throws IOException, InterruptedException {
        Path sample = LocalModels.samples().resolve("hello.wav");
        HttpResponse<byte[]> r = post(e, "/timings", Files.readAllBytes(sample), "audio/wav", Map.of("X-Language", "en"), 300);
        if (r.statusCode() != 200) return Util.obj(Keys.OK, false, Keys.MESSAGE, "/timings: " + errorText(r));
        Object v = Json.parse(new String(r.body(), StandardCharsets.UTF_8));
        List<Object> words = Util.list(Util.map(v).get(Keys.WORDS));
        if (words.isEmpty()) return Util.obj(Keys.OK, false, Keys.MESSAGE, "/timings answered with no words.");
        for (Object o : words) { Map<String, Object> w = Util.map(o); if (!(w.get(Keys.START) instanceof Number) || !(w.get(Keys.END) instanceof Number)) return Util.obj(Keys.OK, false, Keys.MESSAGE, "/timings: each word needs start and end in seconds."); }
        return Util.obj(Keys.OK, true, Keys.KIND, "words", Keys.WORDS, words.subList(0, Math.min(words.size(), 40)), Keys.TEXT, Util.str(Util.map(v), Keys.TEXT),
                Keys.MESSAGE, "Found " + words.size() + " words in the sample (\"Hello from Pixel Studios…\").");
    }

    /** A cut-out host's Test: the sample picture (a drawn apple on a soft background) sent to POST /cutout; a PNG with
     *  a see-through background must come back. */
    static Map<String, Object> testCutout(Map<String, Object> e) throws IOException, InterruptedException {
        byte[] pic = Files.readAllBytes(LocalModels.samples().resolve("cutout-sample.jpg"));
        HttpResponse<byte[]> r = post(e, "/cutout", pic, "image/jpeg", Map.of(), 120);
        if (r.statusCode() != 200) return Util.obj(Keys.OK, false, Keys.MESSAGE, "/cutout: " + errorText(r));
        Path f = LocalModels.testsDir().resolve(Util.str(e, Keys.ID) + "-cutout.png");
        Files.write(f, r.body());
        Boolean bare = Transparency.ofBytes(r.body());
        if (!Boolean.TRUE.equals(bare)) return Util.obj(Keys.OK, false, Keys.KIND, "image", Keys.FILE, UserData.relative(f), Keys.MESSAGE, "/cutout answered, but what came back " + (bare == null ? "isn't a picture" : "still has its background") + ".");
        return Util.obj(Keys.OK, true, Keys.KIND, "image", Keys.FILE, UserData.relative(f), Keys.MESSAGE, "Cut the sample apple out of its background (a see-through PNG).");
    }

    /** (2026-12-31) A scorer's Test: the sample picture with a short description, or the sample voice when the entry says
     *  it scores sound only (media ["audio"]), sent to POST /score; a number must come back, and it is shown. */
    static Map<String, Object> testScore(Map<String, Object> e) throws IOException, InterruptedException {
        List<Object> media = Util.list(e.get(Keys.MEDIA));
        boolean sound = !media.isEmpty() && media.stream().allMatch(m -> "audio".equals(String.valueOf(m)));
        Path sample = LocalModels.samples().resolve(sound ? "hello.wav" : "cutout-sample.jpg");
        String words = sound ? "Hello from Pixel Studios." : "A red apple on a soft background.";
        byte[] req = Json.write(Util.obj(Keys.KIND, sound ? "audio" : "image", Keys.TITLE, "Test", Keys.DESCRIPTION, words, Keys.TEXT, words,
                Keys.FILE, sample.toAbsolutePath().toString(), Keys.MIME, sound ? "audio/wav" : "image/jpeg")).getBytes(StandardCharsets.UTF_8);
        HttpResponse<byte[]> r = post(e, "/score", req, "application/json", Map.of(), 300);
        if (r.statusCode() != 200) return Util.obj(Keys.OK, false, Keys.MESSAGE, "/score: " + errorText(r));
        Map<String, Object> v = Util.map(Json.parse(new String(r.body(), StandardCharsets.UTF_8)));
        if (!(v.get(Keys.SCORE) instanceof Number n)) return Util.obj(Keys.OK, false, Keys.MESSAGE, "/score answered with no score.");
        String scale = Util.str(v, Keys.SCALE);
        return Util.obj(Keys.OK, true, Keys.KIND, "score", Keys.SCORE, n, Keys.SCALE, scale, Keys.TEXT, words,
                Keys.MESSAGE, "Scored the sample " + (sound ? "voice" : "apple picture") + ": " + n + (scale.isEmpty() ? "" : " (" + scale + ")") + ".");
    }

    static Map<String, Object> testRender(Map<String, Object> e) throws IOException, InterruptedException {
        String html = Files.readString(LocalModels.samples().resolve("scene.html"));
        byte[] req = Json.write(Util.obj(Keys.HTML, html, Keys.WIDTH, 540L, Keys.HEIGHT, 960L, Keys.FPS, 24L, Keys.DURATION, 2L)).getBytes(StandardCharsets.UTF_8);
        HttpResponse<byte[]> r = post(e, "/render", req, "application/json", Map.of(), 600);
        if (r.statusCode() != 200) return Util.obj(Keys.OK, false, Keys.MESSAGE, "/render: " + errorText(r));
        Path f = LocalModels.testsDir().resolve(Util.str(e, Keys.ID) + "-render.mp4");
        Files.write(f, r.body());
        double d = Probe.duration(f);
        if (d <= 0) return Util.obj(Keys.OK, false, Keys.MESSAGE, "/render sent something that isn't a video (" + r.body().length + " bytes).");
        return Util.obj(Keys.OK, true, Keys.KIND, "video", Keys.FILE, UserData.relative(f), Keys.DURATION, Util.round3(d), Keys.MESSAGE, "Rendered a " + Util.round3(d) + " s sample scene.");
    }
}
