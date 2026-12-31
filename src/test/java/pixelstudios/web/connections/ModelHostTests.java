package pixelstudios.web.connections;

import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Text;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Test group model_hosts (2026-12-31): the BiRefNet lite, CLIP, DNSMOS, EmbeddingGemma and DreamShaper hosts' own serve.py,
 * with the model replaced by a stand-in (no model is downloaded or run): health without loading, a wrong Host or a web
 * page's Origin, bad input, one good answer of the right shape, the DNSMOS and CLIP sums with fixed numbers, the Memory
 * setting (Low loads and lets go for every request, Automatic loads once), the other settings, and every local model's
 * settings: each has a key, a name, help, at least two choices with the default among them, and its program reads it.
 */
final class ModelHostTests {
    private ModelHostTests() {}

    private static final Path HOSTS = TestEnvironment.ROOT.resolve("user-additional-features/locally hosted models/user-accessible-models");

    record Res(int status, byte[] bytes, String head) {
        String body() { return new String(bytes, StandardCharsets.UTF_8); }
        JsonValue json() { return JsonValue.parse(body()); }
    }

    /** A plain HTTP request over a socket, so the Host and Origin headers can be anything. */
    static Res call(int port, String method, String path, byte[] body, String type, String host, String origin) {
        byte[] b = body == null ? new byte[0] : body;
        try (Socket s = new Socket("127.0.0.1", port)) {
            s.setSoTimeout(60_000);
            OutputStream out = s.getOutputStream();
            String head = method + " " + path + " HTTP/1.1\r\nHost: " + host + "\r\n" + (origin == null ? "" : "Origin: " + origin + "\r\n")
                    + "Content-Type: " + type + "\r\nContent-Length: " + b.length + "\r\nConnection: close\r\n\r\n";
            out.write(head.getBytes(StandardCharsets.ISO_8859_1));
            out.write(b);
            out.flush();
            InputStream in = s.getInputStream();
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            in.transferTo(all);
            byte[] raw = all.toByteArray();
            String text = new String(raw, StandardCharsets.ISO_8859_1);
            int split = text.indexOf("\r\n\r\n");
            byte[] rest = split < 0 ? new byte[0] : java.util.Arrays.copyOfRange(raw, split + 4, raw.length);
            return new Res(Integer.parseInt(text.substring(9, 12)), rest, split < 0 ? text : text.substring(0, split));
        } catch (IOException e) {
            throw new AssertionError("no answer from the host on " + port + ": " + e);
        }
    }

    private record Run(String name, Path dir, int port, Process p) {
        String local() { return "127.0.0.1:" + port; }
        Res get(String path) { return call(port, "GET", path, null, "application/json", local(), null); }
        Res post(String path, String json) { return call(port, "POST", path, json.getBytes(StandardCharsets.UTF_8), "application/json", local(), null); }
        Res postBytes(String path, byte[] data) { return call(port, "POST", path, data, "application/octet-stream", local(), null); }
        List<JsonValue> calls(String file) {
            Path f = dir.resolve(file);
            List<JsonValue> out = new ArrayList<>();
            if (Files.isRegularFile(f)) for (String l : Text.read(f).split("\n")) if (!l.isBlank()) out.add(JsonValue.parse(l));
            return out;
        }
        List<JsonValue> calls() { return calls("calls.jsonl"); }
        long count(String call) { return calls().stream().filter(c -> c.is("call", call)).count(); }
        /** What one of the host's own functions gives, run beside it with the stand-in model. */
        String python(String code) {
            Programs.Out o = Programs.run(Programs.builder("python3", "-c", code).directory(dir.toFile()), 60);
            check(o.code() == 0, o.all());
            return o.stdout().strip();
        }
    }

    /** One host's serve.py in a folder of its own, the stand-in model beside it, with the given settings. */
    private static Run start(TestContext ctx, String name, String tag, Map<String, String> env) {
        Path dir = ctx.tmp().resolve("mh-" + name + "-" + tag);
        Text.write(dir.resolve("serve.py"), Text.bytes(HOSTS.resolve(name).resolve("serve.py")));
        if (Files.isRegularFile(HOSTS.resolve(name).resolve("model.py")))
            Text.write(dir.resolve("model.py"), Text.read(TestEnvironment.ROOT.resolve("src/test/resources/stand_in_onnx_model.py")));
        int port = Programs.freePort();
        Process p = Programs.start(dir.resolve("host.log"), env, "python3", dir.resolve("serve.py"), "--port", port);
        for (int i = 0; i < 100 && !Programs.listening(port); i++) sleep(100);
        check(Programs.listening(port), Text.read(dir.resolve("host.log")));
        return new Run(name, dir, port, p);
    }

    private static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }

    static void modelHosts(TestContext ctx) {
        settingsOfEveryModel();
        Path pic = ctx.tmp().resolve("mh-picture.jpg");
        Text.write(pic, new byte[] {(byte) 0xff, (byte) 0xd8, 1, 2, 3});
        Run r = start(ctx, "birefnet-lite-cutout", "auto", Map.of());
        try { guarded(r, "cutout"); cutout(r, pic); } finally { Programs.kill(r.p()); }
        Run low = start(ctx, "birefnet-lite-cutout", "low", Map.of("PS_SET_MEMORY", "low"));
        try { lowMemory(low, () -> eq(low.postBytes("/cutout", Text.bytes(pic)).status(), 200)); } finally { Programs.kill(low.p()); }
        Run c = start(ctx, "clip-match-score", "auto", Map.of());
        try { guarded(c, "score"); clip(c, pic); } finally { Programs.kill(c.p()); }
        Run c9 = start(ctx, "clip-match-score", "nine", Map.of("PS_SET_FRAMES", "9", "PS_SET_MEMORY", "nonsense"));
        try {
            eq(c9.post("/score", score(pic, "video/mp4", "a cat on a wall")).status(), 200);
            check(c9.calls().stream().filter(x -> x.is("call", "frames")).findFirst().orElseThrow().get("times").size() == 9, c9.calls());
            check(c9.get("/health").json().is("memory", "auto"), "an unknown choice is the default");
        } finally { Programs.kill(c9.p()); }
        Run d = start(ctx, "dnsmos-voice-score", "auto", Map.of());
        try { guarded(d, "score"); dnsmos(d, pic); } finally { Programs.kill(d.p()); }
        Run g = start(ctx, "embeddinggemma-300m", "auto", Map.of());
        try { guarded(g, "embedder"); gemma(g, 0); } finally { Programs.kill(g.p()); }
        Run g8 = start(ctx, "embeddinggemma-300m", "eight", Map.of("PS_SET_BATCH", "8"));
        try { gemma(g8, 8); } finally { Programs.kill(g8.p()); }
        if (!TestEnvironment.WINDOWS) dreamshaper(ctx);   // the stand-in draw-things-cli is a script run by its first line, as on a Mac
    }

    /** health answers without loading the model; a wrong Host or a web page's Origin is refused; nothing reached the model. */
    private static void guarded(Run r, String role) {
        Res h = r.get("/health");
        check(h.status() == 200 && h.json().is("role", role) && h.json().get("loaded").isFalse() && h.json().is("memory", "auto"), h.body());
        eq(call(r.port(), "GET", "/health", null, "application/json", "evil.example:" + r.port(), null).status(), 403);
        eq(call(r.port(), "GET", "/health", null, "application/json", r.local(), "https://evil.example").status(), 403);
        eq(call(r.port(), "POST", "/score", "{}".getBytes(StandardCharsets.UTF_8), "application/json", "localhost:" + r.port(), "null").status(), 403);
        eq(r.post("/nowhere", "{}").status(), 404);
        check(r.calls().isEmpty(), r.calls());
    }

    private static void cutout(Run r, Path pic) {
        eq(r.postBytes("/cutout", new byte[0]).status(), 400);
        Res bad = r.postBytes("/cutout", "not a picture".getBytes(StandardCharsets.UTF_8));
        check(bad.status() == 400 && bad.json().str("error").contains("picture"), bad.body());
        eq(r.postBytes("/cutout", "EMPTY".getBytes(StandardCharsets.UTF_8)).status(), 422);
        Res ok = r.postBytes("/cutout?crop=1", Text.bytes(pic));
        check(ok.status() == 200 && ok.head().contains("image/png") && ok.head().contains("X-Width: 2") && ok.bytes()[1] == 'P', ok.head());
        check(r.count("load") == 1 && r.count("unload") == 0, "Automatic keeps it loaded between pictures", r.calls());
    }

    /** Low memory: the model is loaded for each request and let go after it. */
    private static void lowMemory(Run r, Runnable request) {
        request.run();
        request.run();
        check(r.count("load") == 2 && r.count("unload") == 2 && r.calls().stream().filter(c -> c.is("call", "load")).allMatch(c -> c.get("low").isTrue()), r.calls());
        check(r.get("/health").json().get("loaded").isFalse());
    }

    private static String score(Path file, String mime, String description) {
        return JsonValue.obj("kind", mime.split("/")[0], "title", "Test", "description", description, "text", "", "file", file.toAbsolutePath().toString(), "mime", mime).toString();
    }

    private static void clip(Run r, Path pic) {
        Res sound = r.post("/score", score(pic, "audio/wav", "a cat"));
        check(sound.status() == 400 && sound.json().str("error").contains("sound"), sound.body());
        eq(r.post("/score", score(pic.resolveSibling("nothing.jpg"), "image/jpeg", "a cat")).status(), 400);
        eq(r.post("/score", score(pic, "image/jpeg", "")).status(), 400);
        eq(r.post("/score", "[1]").status(), 400);
        check(r.calls().isEmpty(), r.calls());
        Res img = r.post("/score", score(pic, "image/jpeg", "a cat on a wall"));
        check(img.status() == 200 && img.json().dbl("score") == 0.75 && img.json().is("scale", "0-1"), img.body());   // min(1, 2.5 x 0.3)
        eq(r.post("/score", score(pic, "video/mp4", "a cat on a wall")).status(), 200);
        JsonValue frames = r.calls().stream().filter(c -> c.is("call", "frames")).findFirst().orElseThrow();
        eq(frames.get("times").toString(), "[1.0,3.0,5.0,7.0,9.0]");   // five moments spread through the stand-in's 10 s video
        check(r.count("load") == 1 && r.count("unload") == 0, r.calls());
        eq(r.python("import serve; print(serve.match(serve.cosine([1, 0], [0.2, 0.9797958971132712])), serve.match(-0.4), serve.match(0.7))"), "0.5 0.0 1.0");
    }

    private static void dnsmos(Run r, Path pic) {
        Res pictureSent = r.post("/score", score(pic, "image/jpeg", "x"));
        check(pictureSent.status() == 400 && pictureSent.json().str("error").contains("voice"), pictureSent.body());
        eq(r.post("/score", score(pic.resolveSibling("nothing.wav"), "audio/wav", "")).status(), 400);
        Res ok = r.post("/score", score(pic, "audio/wav", ""));
        JsonValue j = ok.json();
        // raw 3.0, 4.0, 3.5 in each window, through Microsoft's corrections
        check(ok.status() == 200 && j.dbl("score") == 3.121 && j.is("scale", "1-5") && j.get("details").dbl("speech") == 2.912 && j.get("details").dbl("background") == 3.934, ok.body());
        check(r.calls().stream().filter(c -> c.is("call", "raw_scores")).allMatch(c -> c.num("samples") == 144160) && r.count("raw_scores") == 2, r.calls());
        eq(r.python("import serve; print(len(serve.windows(144160)), len(serve.windows(16000 * 20)), serve.windows(16000 * 11)[1])"), "1 11 (16000, 160160)");
        eq(r.python("import serve; print(round(serve.corrected(4.0, serve.OVERALL), 6))"), "3.424315");
    }

    private static void gemma(Run r, int batch) {
        eq(r.post("/embed", "{\"texts\": []}").status(), 400);
        eq(r.post("/embed", "{\"texts\": [1]}").status(), 400);
        StringBuilder many = new StringBuilder("{\"texts\": [");
        for (int i = 0; i < 9; i++) many.append(i == 0 ? "" : ",").append("\"text ").append(i).append('"');
        Res ok = r.post("/embed", many.append("]}").toString());
        check(ok.status() == 200 && ok.json().get("vectors").size() == 9 && ok.json().get("vectors").get(0).size() == 2, ok.body());
        List<Long> parts = r.calls().stream().filter(c -> c.is("call", "embed")).map(c -> c.num("texts")).toList();
        eq(parts, batch == 8 ? List.of(8L, 1L) : List.of(9L));   // Texts at a time: all unless the setting says 8
    }

    /** DreamShaper's own serve.py with a stand-in draw-things-cli: the model file, its steps and clip skip, the safe words, the size setting. */
    private static void dreamshaper(TestContext ctx) {
        Path cli = ctx.tmp().resolve("mh-draw-things").resolve("draw-things-cli");
        Text.write(cli, Text.read(TestEnvironment.ROOT.resolve("src/test/resources/stand_in_draw_things.py")));
        check(cli.toFile().setExecutable(true));
        for (String size : List.of("", "512")) {
            Map<String, String> env = size.isEmpty() ? Map.of("DRAW_THINGS_CLI", cli.toString()) : Map.of("DRAW_THINGS_CLI", cli.toString(), "PS_SET_SIZE", size);
            Run r = start(ctx, "dreamshaper-v8", "size" + size, env);
            try {
                eq(call(r.port(), "GET", "/health", null, "application/json", "evil.example:" + r.port(), null).status(), 403);
                eq(r.post("/generate", "{\"prompt\": \"\"}").status(), 400);
                Res ok = r.post("/generate", "{\"prompt\": \"a lighthouse at dusk\", \"width\": 1024, \"height\": 768}");
                check(ok.status() == 200 && ok.head().contains("image/png"), ok.head(), ok.body());
                String all = String.join(" ", lastCli(cli));
                check(all.contains("--model dreamshaper_v8_f16.ckpt") && all.contains("--steps 25") && all.contains("\"clipSkip\": 1") && all.contains("--offline"), all);
                check(all.contains("nsfw") && all.contains("fully clothed") && !all.toLowerCase(Locale.ROOT).contains("masterpiece"), all);
                check(all.contains(size.isEmpty() ? "--width 768 --height 576" : "--width 512 --height 384"), all);
            } finally { Programs.kill(r.p()); }
        }
    }

    private static List<String> lastCli(Path cli) {
        String[] lines = Text.read(cli.resolveSibling("cli.jsonl")).strip().split("\n");
        return JsonValue.parse(lines[lines.length - 1]).strs();
    }

    /** Every local model's settings: a key, a name, help, two choices or more with the default among them, and a program in its folder that reads PS_SET_<KEY>. */
    private static void settingsOfEveryModel() {
        int seen = 0;
        try (Stream<Path> dirs = Files.list(HOSTS)) {
            for (Path dir : dirs.filter(Files::isDirectory).sorted().toList()) {
                Path f = dir.resolve("pixel-host.json");
                if (!Files.isRegularFile(f)) continue;
                JsonValue settings = JsonValue.parse(Text.read(f)).opt("settings");
                if (settings.isNull()) continue;
                StringBuilder code = new StringBuilder();
                try (Stream<Path> files = Files.list(dir)) {
                    for (Path p : files.filter(p -> p.getFileName().toString().matches(".*\\.(py|js|sh)")).toList()) code.append(Text.read(p));
                }
                for (JsonValue s : settings) {
                    String key = s.str("key");
                    check(key.matches("[a-z][a-z_]{0,29}") && !s.str("name").isBlank() && s.str("help").length() > 20, dir.getFileName(), s);
                    List<String> values = s.get("choices").strs("value");
                    check(values.size() >= 2 && values.contains(s.str("default")) && s.get("choices").all(c -> !c.str("name").isBlank()), dir.getFileName(), s);
                    check(code.indexOf("PS_SET_" + key.toUpperCase(Locale.ROOT)) >= 0, dir.getFileName() + " doesn't read PS_SET_" + key.toUpperCase(Locale.ROOT));
                    seen++;
                }
            }
        } catch (IOException e) {
            throw new AssertionError(e);
        }
        check(seen >= 8, "settings found: " + seen);
    }
}
