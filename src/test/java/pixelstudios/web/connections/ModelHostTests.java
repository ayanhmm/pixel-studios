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
 * Then the older models that got settings: no setting asks the same of their libraries as before (see olderModels).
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
        olderModels(ctx);
    }

    /**
     * The older models that got settings on 2026-12-31: with no setting each asks its library for the same as before
     * (loaded once at start, the same threads and memory options, one run per request), and each setting changes what it says.
     * Their own serve.py runs with stand-in libraries (src/test/resources/stand_in_python_libs.py), Node's HyperFrames
     * host with a stand-in HyperFrames, Anything V3 with the stand-in draw-things-cli.
     */
    private static void olderModels(TestContext ctx) {
        Run k = startOlder(ctx, "kokoro-voice", "auto", Map.of());
        try {
            check(k.get("/health").json().get("voices").strs().contains("af_heart"), k.get("/health").body());
            eq(k.count("kokoro"), 1L);   // loaded once at start, as before
            eq(post(k, "/speak", "{\"text\": \"Hello there\", \"language\": \"en\"}").status(), 200);
            check(k.count("kokoro") == 1 && k.count("from_session") == 0 && k.count("session") == 0, k.calls());
        } finally { Programs.kill(k.p()); }
        Run kl = startOlder(ctx, "kokoro-voice", "low", Map.of("PS_SET_MEMORY", "low"));
        try {
            check(kl.get("/health").json().get("voices").strs().contains("af_heart") && kl.calls().isEmpty(), kl.calls());   // voices without the model
            for (int i = 0; i < 2; i++) eq(post(kl, "/speak", "{\"text\": \"Hello there\", \"language\": \"en\"}").status(), 200);
            eq(kl.count("from_session"), 2L);   // loaded for each line
            check(kl.calls().stream().filter(c -> c.is("call", "session")).allMatch(c -> c.get("arena").isFalse() && c.num("threads") == 1), kl.calls());
        } finally { Programs.kill(kl.p()); }

        Run g = startOlder(ctx, "goonj-voice", "auto", Map.of());
        try {
            eq(g.get("/health").status(), 200);
            check(g.count("kmodel") == 1 && g.calls().stream().anyMatch(c -> c.is("call", "threads") && c.num("n") == 4), g.calls());
        } finally { Programs.kill(g.p()); }
        Run gl = startOlder(ctx, "goonj-voice", "low", Map.of("PS_SET_MEMORY", "low", "PS_SET_THREADS", "2"));
        try {
            eq(gl.get("/health").status(), 200);
            check(gl.count("kmodel") == 0 && gl.calls().stream().anyMatch(c -> c.is("call", "threads") && c.num("n") == 2), gl.calls());
        } finally { Programs.kill(gl.p()); }

        String nine = "{\"texts\": [\"a\", \"b\", \"c\", \"d\", \"e\", \"f\", \"g\", \"h\", \"i\"]}";
        Run e = startOlder(ctx, "multilingual-e5-small", "auto", Map.of());
        try {
            for (int i = 0; i < 2; i++) check(post(e, "/embed", nine).json().get("vectors").size() == 9);
            List<JsonValue> sessions = e.calls().stream().filter(c -> c.is("call", "session")).toList();
            check(sessions.size() == 1 && sessions.get(0).num("threads") == 2 && sessions.get(0).get("arena").isTrue(), e.calls());
            eq(e.calls().stream().filter(c -> c.is("call", "run")).map(c -> c.num("texts")).toList(), List.of(9L, 9L));
        } finally { Programs.kill(e.p()); }
        Run el = startOlder(ctx, "multilingual-e5-small", "low", Map.of("PS_SET_MEMORY", "low", "PS_SET_BATCH", "8"));
        try {
            for (int i = 0; i < 2; i++) check(post(el, "/embed", nine).json().get("vectors").size() == 9);
            List<JsonValue> sessions = el.calls().stream().filter(c -> c.is("call", "session")).toList();
            check(sessions.size() == 2 && sessions.stream().allMatch(c -> c.get("arena").isFalse() && c.num("threads") == 1), el.calls());
            eq(el.calls().stream().filter(c -> c.is("call", "run")).map(c -> c.num("texts")).toList(), List.of(8L, 1L, 8L, 1L));
        } finally { Programs.kill(el.p()); }

        Run rb = startOlder(ctx, "rembg-cutout", "auto", Map.of());
        try {
            eq(rb.get("/health").status(), 200);
            check(rb.count("new_session") == 1 && rb.calls().get(0).get("low").isNull(), rb.calls());   // loaded at start, its own options
        } finally { Programs.kill(rb.p()); }
        Run rl = startOlder(ctx, "rembg-cutout", "low", Map.of("PS_SET_MEMORY", "low"));
        try {
            eq(rl.get("/health").status(), 200);
            eq(rl.count("new_session"), 0L);   // loaded for each picture instead
        } finally { Programs.kill(rl.p()); }

        hyperframes(ctx);
        if (!TestEnvironment.WINDOWS) anythingSize(ctx);
    }

    private static Res post(Run r, String path, String json) { return r.post(path, json); }

    /** An older host's serve.py in a folder of its own, with stand-in libraries on its path. */
    private static Run startOlder(TestContext ctx, String name, String tag, Map<String, String> settings) {
        Path dir = ctx.tmp().resolve("mh-old-" + name + "-" + tag);
        Text.write(dir.resolve("serve.py"), Text.bytes(HOSTS.resolve(name).resolve("serve.py")));
        Programs.Out made = Programs.run(Programs.builder("python3", TestEnvironment.ROOT.resolve("src/test/resources/stand_in_python_libs.py"), dir), 60);
        check(made.code() == 0, made.all());
        Map<String, String> env = new java.util.HashMap<>(settings);
        env.put("PYTHONPATH", dir.resolve("libs").toString());
        int port = Programs.freePort();
        Process p = Programs.start(dir.resolve("host.log"), env, "python3", dir.resolve("serve.py"), "--port", port);
        for (int i = 0; i < 100 && !Programs.listening(port); i++) sleep(100);
        check(Programs.listening(port), Text.read(dir.resolve("host.log")));
        return new Run(name, dir, port, p);
    }

    /** HyperFrames' host with a stand-in HyperFrames: no memory flags with no setting, as before; low and fast add theirs. */
    private static void hyperframes(TestContext ctx) {
        if (which("node") == null) { System.out.println("  (HyperFrames' Memory setting left out: no node here)"); return; }
        Map<String, String> flags = new java.util.LinkedHashMap<>();
        flags.put("", "[]");
        flags.put("low", "[\"--low-memory-mode\"]");
        flags.put("fast", "[\"--no-low-memory-mode\",\"--workers\",\"2\"]");
        for (Map.Entry<String, String> f : flags.entrySet()) {
            Path dir = ctx.tmp().resolve("mh-hyperframes-" + (f.getKey().isEmpty() ? "auto" : f.getKey()));
            Text.write(dir.resolve("serve.js"), Text.bytes(HOSTS.resolve("hyperframes-render").resolve("serve.js")));
            Path pkg = dir.resolve("node_modules").resolve("hyperframes");
            Text.write(pkg.resolve("package.json"), "{\"name\": \"hyperframes\", \"bin\": \"cli.js\"}");
            Text.write(pkg.resolve("cli.js"), "const fs = require(\"fs\");\n"
                    + "fs.appendFileSync(process.env.STAND_IN_LOG, JSON.stringify(process.argv.slice(2)) + \"\\n\");\n"
                    + "fs.writeFileSync(\"out.mp4\", \"stand-in\");\n");
            Map<String, String> env = new java.util.HashMap<>(Map.of("STAND_IN_LOG", dir.resolve("argv.jsonl").toString(), "HYPERFRAMES_BROWSER_PATH", "stand-in"));
            if (!f.getKey().isEmpty()) env.put("PS_SET_MEMORY", f.getKey());
            int port = Programs.freePort();
            Process p = Programs.start(dir.resolve("host.log"), env, "node", dir.resolve("serve.js"), "--port", port);
            try {
                for (int i = 0; i < 100 && !Programs.listening(port); i++) sleep(100);
                check(Programs.listening(port), Text.read(dir.resolve("host.log")));
                Res ok = call(port, "POST", "/render", "{\"html\": \"<p>Hi</p>\", \"width\": 320, \"height\": 240}".getBytes(StandardCharsets.UTF_8),
                        "application/json", "127.0.0.1:" + port, null);
                check(ok.status() == 200, ok.status(), ok.body(), Text.read(dir.resolve("host.log")));
                JsonValue argv = JsonValue.parse(Text.read(dir.resolve("argv.jsonl")).strip());
                List<String> after = argv.strs().subList(5, argv.size());   // render -o out.mp4 --quality standard, then the setting's flags
                eq(JsonValue.parse(f.getValue()).strs(), after);
            } finally { Programs.kill(p); }
        }
    }

    /** Anything V3 (Mac) with the stand-in draw-things-cli: 768 pixels on the longest side with no setting, as before; 512 with the setting. */
    private static void anythingSize(TestContext ctx) {
        Path cli = ctx.tmp().resolve("mh-draw-things-anything").resolve("draw-things-cli");
        Text.write(cli, Text.read(TestEnvironment.ROOT.resolve("src/test/resources/stand_in_draw_things.py")));
        check(cli.toFile().setExecutable(true));
        for (String size : List.of("", "512")) {
            Map<String, String> env = size.isEmpty() ? Map.of("DRAW_THINGS_CLI", cli.toString()) : Map.of("DRAW_THINGS_CLI", cli.toString(), "PS_SET_SIZE", size);
            Run r = start(ctx, "anything-v3", "size" + size, env);
            try {
                Res ok = r.post("/generate", "{\"prompt\": \"a lighthouse at dusk\", \"width\": 1024, \"height\": 768}");
                check(ok.status() == 200, ok.head(), ok.body());
                String all = String.join(" ", lastCli(cli));
                check(all.contains(size.isEmpty() ? "--width 768 --height 576" : "--width 512 --height 384"), all);
            } finally { Programs.kill(r.p()); }
        }
    }

    private static String which(String name) {
        for (String d : System.getenv().getOrDefault("PATH", "").split(java.io.File.pathSeparator)) {
            Path p = Path.of(d.replace("\"", ""), TestEnvironment.WINDOWS ? name + ".exe" : name);
            if (Files.isRegularFile(p) && Files.isExecutable(p)) return p.toString();
        }
        return null;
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
        eq(r.post("/score", JsonValue.parse(score(pic, "image/jpeg", "")).with("title", "").toString()).status(), 400);   // nothing to match the picture with
        eq(r.post("/score", "[1]").status(), 400);
        check(r.calls().isEmpty(), r.calls());
        Res img = r.post("/score", score(pic, "image/jpeg", "a cat on a wall"));
        check(img.status() == 200 && img.json().dbl("score") == 0.75 && img.json().is("scale", "0-1"), img.body());   // min(1, 2.5 x 0.3)
        eq(r.post("/score", score(pic, "video/mp4", "a cat on a wall")).status(), 200);
        JsonValue frames = r.calls().stream().filter(c -> c.is("call", "frames")).findFirst().orElseThrow();
        eq(frames.get("times").toString().replace(" ", ""), "[1.0,3.0,5.0,7.0,9.0]");   // five moments spread through the stand-in's 10 s video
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
        eq(r.python("import serve; print(round(serve.corrected(4.0, serve.OVERALL), 6))"), "3.425279");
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
