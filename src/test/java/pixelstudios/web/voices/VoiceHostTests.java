package pixelstudios.web.voices;

import testsupport.helpers.Fixtures;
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
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CompletableFuture;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Test group voice_hosts (2026-12-29): the Qwen3-TTS and Indic-Mio hosts' own serve.py and engine.py, with their model
 * replaced by a stand-in (no model is downloaded): health, bad input, long text, a wrong Host or a web page's Origin,
 * Hindi sent to Qwen, two lines at once (spoken one after the other), what reaches the model, and letting it go when idle.
 * (2026-12-31) The same for the two small Qwen3-TTS hosts: the chosen ready voice reaches the model, Hindi is refused, and
 * the sample-copying one refuses a line without a voice sample.
 */
final class VoiceHostTests {
    private VoiceHostTests() {}

    private static final Path HOSTS = TestEnvironment.ROOT.resolve("user-additional-features/locally hosted models/user-accessible-models");

    record Res(int status, String body) {
        JsonValue json() { return JsonValue.parse(body); }
    }

    /** A plain HTTP request over a socket, so the Host and Origin headers can be anything. */
    static Res call(int port, String method, String path, String body, String host, String origin) {
        byte[] b = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
        try (Socket s = new Socket("127.0.0.1", port)) {
            s.setSoTimeout(60_000);
            OutputStream out = s.getOutputStream();
            String head = method + " " + path + " HTTP/1.1\r\nHost: " + host + "\r\n" + (origin == null ? "" : "Origin: " + origin + "\r\n")
                    + "Content-Type: application/json\r\nContent-Length: " + b.length + "\r\nConnection: close\r\n\r\n";
            out.write(head.getBytes(StandardCharsets.ISO_8859_1));
            out.write(b);
            out.flush();
            InputStream in = s.getInputStream();
            ByteArrayOutputStream all = new ByteArrayOutputStream();
            in.transferTo(all);
            String text = all.toString(StandardCharsets.ISO_8859_1);
            int split = text.indexOf("\r\n\r\n");
            return new Res(Integer.parseInt(text.substring(9, 12)), split < 0 ? "" : new String(all.toByteArray(), split + 4, all.size() - split - 4, StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new AssertionError("no answer from the host on " + port + ": " + e);
        }
    }

    static Res post(int port, JsonValue body) { return call(port, "POST", "/speak", body.toString(), "127.0.0.1:" + port, null); }

    /** One host's files in a folder of its own, the stand-in model beside them, started with a short idle time. */
    private record Run(Path dir, int port, Process p) {
        List<JsonValue> calls() {
            Path f = dir.resolve("calls.jsonl");
            List<JsonValue> out = new ArrayList<>();
            if (Files.isRegularFile(f)) for (String l : Text.read(f).split("\n")) if (!l.isBlank()) out.add(JsonValue.parse(l));
            return out;
        }
        JsonValue lastGenerate() { return calls().stream().filter(c -> c.is("call", "generate")).reduce((a, b) -> b).orElseThrow(); }
    }

    private static Run start(TestContext ctx, String name) { return start(ctx, name, "", java.util.Map.of()); }

    private static Run start(TestContext ctx, String name, String tag, java.util.Map<String, String> env) {
        Path dir = ctx.tmp().resolve("vh-" + name + tag);
        for (String f : List.of("serve.py", "engine.py", "pixel-host.json")) Text.write(dir.resolve(f), Text.bytes(HOSTS.resolve(name).resolve(f)));
        Text.write(dir.resolve("model.py"), Fixtures.standInVoiceModel());
        Text.write(dir.resolve("engine.py"), Text.read(dir.resolve("engine.py")).replaceAll("(?m)^NEED_GB = .*$", "NEED_GB = 0"));   // the stand-in needs none: how much this computer has free doesn't matter
        int port = Programs.freePort();
        Process p = Programs.start(dir.resolve("host.log"), env, "python3", dir.resolve("serve.py"), "--port", port, "--idle", 0.05);
        for (int i = 0; i < 100 && !Programs.listening(port); i++) sleep(100);
        check(Programs.listening(port), Text.read(dir.resolve("host.log")));
        return new Run(dir, port, p);
    }

    private static void sleep(long ms) { try { Thread.sleep(ms); } catch (InterruptedException e) { Thread.currentThread().interrupt(); } }

    static void voiceHosts(TestContext ctx) {
        Run q = start(ctx, "qwen3-tts-voice");
        try { contract(q, "en"); qwen(q); } finally { Programs.kill(q.p()); }
        Run m = start(ctx, "indic-mio-voice");
        try { contract(m, "hi"); mio(m); } finally { Programs.kill(m.p()); }
        Run ml = start(ctx, "indic-mio-voice", "-low", java.util.Map.of("PS_SET_MEMORY", "low"));
        try { letGoEachLine(ml); } finally { Programs.kill(ml.p()); }
        Run sv = start(ctx, "qwen3-tts-small-voices");
        try { contract(sv, "en", "aiden"); smallVoices(sv); } finally { Programs.kill(sv.p()); }
        Run sc = start(ctx, "qwen3-tts-small-copy");
        try { contract(sc, "en", "sample"); smallCopy(sc); } finally { Programs.kill(sc.p()); }
        Run ix = start(ctx, "indextts-voice");
        try { contract(ix, "en", "sample"); borrowed(ix); } finally { Programs.kill(ix.p()); }
    }

    /** A 1 s WAV in base64, as the studio sends a voice card's sample. */
    private static String sample() {
        byte[] pcm = new byte[48000];
        for (int i = 0; i < 24000; i++) { short v = (short) (6000 * Math.sin(i / 10.0)); pcm[2 * i] = (byte) v; pcm[2 * i + 1] = (byte) (v >> 8); }
        ByteArrayOutputStream w = new ByteArrayOutputStream();
        w.writeBytes("RIFF".getBytes()); le(w, 36 + pcm.length, 4); w.writeBytes("WAVEfmt ".getBytes()); le(w, 16, 4); le(w, 1, 2); le(w, 1, 2);
        le(w, 24000, 4); le(w, 48000, 4); le(w, 2, 2); le(w, 16, 2); w.writeBytes("data".getBytes()); le(w, pcm.length, 4); w.writeBytes(pcm);
        return Base64.getEncoder().encodeToString(w.toByteArray());
    }

    private static void le(ByteArrayOutputStream w, int v, int n) { for (int i = 0; i < n; i++) w.write((v >> (8 * i)) & 0xff); }

    private static JsonValue good(String lang) { return good(lang, lang.equals("en") ? "warm_narrator" : "sample"); }

    private static JsonValue good(String lang, String voice) { return JsonValue.obj("text", "Hello there. How are you?", "language", lang, "voice", voice, "seed", 7, "voice_sample", sample()); }

    /** What both hosts do the same: health, the Host and Origin checks, bad input, long text, two lines at once, idle. */
    private static void contract(Run r, String lang) { contract(r, lang, lang.equals("en") ? "warm_narrator" : "sample"); }

    private static void contract(Run r, String lang, String voice) {
        int port = r.port();
        Res h = call(port, "GET", "/health", null, "127.0.0.1:" + port, null);
        check(h.status() == 200 && h.json().is("role", "voice") && h.json().get("languages").contains(lang) && h.json().get("loaded").isFalse(), h);
        eq(call(port, "GET", "/health", null, "evil.example:" + port, null).status(), 403);
        eq(call(port, "GET", "/health", null, "127.0.0.1:" + port, "https://evil.example").status(), 403);
        eq(call(port, "POST", "/speak", good(lang, voice).toString(), "localhost:" + port, "null").status(), 403);
        eq(call(port, "POST", "/speak", "not json", "127.0.0.1:" + port, null).status(), 400);
        for (JsonValue bad : List.of(good(lang, voice).with("text", ""), good(lang, voice).with("text", "a".repeat(601)), good(lang, voice).with("seed", "x"),
                good(lang, voice).with("seed", -1), good(lang, voice).with("direction", "d".repeat(301)), good(lang, voice).with("speed", 5)))
            eq(post(port, bad).status(), 400, bad.without("voice_sample"));
        check(r.calls().isEmpty(), r.calls());   // nothing reached the model, and it wasn't loaded
        // two lines at once: both spoken, one after the other
        CompletableFuture<Res> a = CompletableFuture.supplyAsync(() -> post(port, good(lang, voice)));
        CompletableFuture<Res> b = CompletableFuture.supplyAsync(() -> post(port, good(lang, voice).with("text", "Second line.")));
        Res ra = a.join(), rb = b.join();
        check(ra.status() == 200 && rb.status() == 200, ra.status(), rb.status(), ra.body(), rb.body());
        List<JsonValue> gens = r.calls().stream().filter(c -> c.is("call", "generate")).toList();
        check(gens.size() == 2 && gens.stream().allMatch(c -> c.get("at_once").num() == 1), gens);
        check(r.calls().stream().filter(c -> c.is("call", "load")).count() == 1, r.calls());
        check(call(port, "GET", "/health", null, "127.0.0.1:" + port, null).json().get("loaded").isTrue());
        // let go after its idle time (3 s here), loaded again for the next line
        for (int i = 0; i < 40 && r.calls().stream().noneMatch(c -> c.is("call", "unload")); i++) sleep(250);
        check(r.calls().stream().anyMatch(c -> c.is("call", "unload")), r.calls());
        check(call(port, "GET", "/health", null, "127.0.0.1:" + port, null).json().get("loaded").isFalse());
    }

    /** Indic-Mio with the Memory setting on Low: loaded for each line and let go after it (Automatic, above, loads once). */
    private static void letGoEachLine(Run r) {
        for (int i = 0; i < 2; i++) eq(post(r.port(), good("hi")).status(), 200);
        check(r.calls().stream().filter(c -> c.is("call", "load")).count() == 2 && r.calls().stream().filter(c -> c.is("call", "unload")).count() == 2, r.calls());
        check(call(r.port(), "GET", "/health", null, "127.0.0.1:" + r.port(), null).json().get("loaded").isFalse());
    }

    /** Qwen: English only (Devanagari names goonj); the description and the direction become its one instruction. */
    private static void qwen(Run r) {
        Res hi = post(r.port(), good("en").with("text", "नमस्ते दोस्तों"));
        check(hi.status() == 400 && hi.json().str("error").contains("goonj"), hi);
        eq(post(r.port(), good("en").with("voice", "nobody")).status(), 400);
        eq(post(r.port(), good("en").with("voice_description", "A tired old man.", "direction", "Say it in a frightened whisper.")).status(), 200);
        JsonValue g = r.lastGenerate();
        check(g.is("instruct", "A tired old man. Say it in a frightened whisper.") && g.get("seed").num() == 7, g);
        eq(post(r.port(), good("en").with("emotion", "sad")).status(), 200);
        check(r.lastGenerate().str("instruct").endsWith("Say it in a sad way.") && r.lastGenerate().str("instruct").contains("warm"), r.lastGenerate());
    }

    /** Indic-Mio: needs a voice sample; the emotion's tag goes at the end of each sentence, by language; none when no honest tag. */
    private static void mio(Run r) {
        Res none = post(r.port(), good("hi").without("voice_sample"));
        check(none.status() == 400 && none.json().str("error").contains("sample"), none);
        eq(post(r.port(), good("hi").with("text", "यह अच्छा है। सच में!", "emotion", "sad")).status(), 200);
        JsonValue g = r.lastGenerate();
        check(g.get("sentences").strs().equals(List.of("यह अच्छा है। <sad>", "सच में! <sad>")) && g.get("sample_b64").num() > 1000, g);
        eq(post(r.port(), good("en").with("text", "Come closer.", "emotion", "whisper")).status(), 200);
        check(r.lastGenerate().get("sentences").strs().equals(List.of("Come closer. <whisper>")), r.lastGenerate());
        eq(post(r.port(), good("hi").with("text", "चुप रहो।", "emotion", "whisper")).status(), 200);
        check(r.lastGenerate().get("sentences").strs().equals(List.of("चुप रहो।")), r.lastGenerate());   // no whisper tag in Indian languages
    }

    /** The small Qwen with ready voices: the chosen voice reaches the model as its speaker; Hindi and unknown voices are refused. */
    private static void smallVoices(Run r) {
        Res hi = post(r.port(), good("en", "ryan").with("text", "नमस्ते दोस्तों"));
        check(hi.status() == 400 && hi.json().str("error").contains("goonj"), hi);
        eq(post(r.port(), good("en", "warm_narrator")).status(), 400);
        eq(post(r.port(), good("en", "sohee").without("voice_sample")).status(), 200);
        check(r.lastGenerate().is("speaker", "sohee") && r.lastGenerate().get("seed").num() == 7 && !r.lastGenerate().has("instruct"), r.lastGenerate());
        eq(post(r.port(), good("en", "").without("voice_sample")).status(), 200);
        check(r.lastGenerate().is("speaker", "ryan"), r.lastGenerate());   // no voice chosen: the first
        Res h = call(r.port(), "GET", "/health", null, "127.0.0.1:" + r.port(), null);
        check(h.json().get("voices").strs().subList(0, 2).equals(List.of("ryan", "aiden")) && h.json().get("voices").size() == 9, h);
    }

    /** (2027-01-01) IndexTTS: no voice sample, no line; the emotion recording and the strength reach the model; a long line goes in short parts. */
    private static void borrowed(Run r) {
        Res none = post(r.port(), good("en", "sample").without("voice_sample"));
        check(none.status() == 400 && none.json().str("error").contains("voice sample"), none);
        eq(post(r.port(), good("en", "sample").with("text", "नमस्ते दोस्तों")).status(), 400);
        eq(post(r.port(), good("en", "sample").with("emotion_sample", 5)).status(), 400);
        eq(post(r.port(), good("en", "sample").with("emotion_sample", "!!not base64!!")).status(), 400);
        eq(post(r.port(), good("en", "sample")).status(), 200);
        JsonValue g = r.lastGenerate();
        check(g.get("feeling").num() == 0 && g.get("voice").num() > 40000 && g.dbl("strength") == 1, g);
        String say = "She and I talked on the phone almost every day. But whenever I asked to visit, there was a reason, and then another one, until I stopped asking her about it at all.";
        eq(post(r.port(), good("en", "sample").with("emotion_sample", sample(), "intensity", 0.6, "text", say)).status(), 200);
        g = r.lastGenerate();
        List<String> parts = g.get("parts").strs();
        check(g.get("feeling").num() > 40000 && g.dbl("strength") == 0.6 && g.get("keep").isFalse(), g);
        check(parts.size() == 3 && parts.stream().allMatch(x -> x.length() <= 90) && String.join(" ", parts).equals(say), parts);
    }

    /** The small Qwen that copies a sample: no sample, no line; the decoded sample reaches the model; Hindi is refused. */
    private static void smallCopy(Run r) {
        Res none = post(r.port(), good("en", "sample").without("voice_sample"));
        check(none.status() == 400 && none.json().str("error").contains("voice sample"), none);
        Res hi = post(r.port(), good("en", "sample").with("text", "नमस्ते दोस्तों"));
        check(hi.status() == 400 && hi.json().str("error").contains("goonj"), hi);
        eq(post(r.port(), good("en", "sample").with("voice_sample", "!!not base64!!")).status(), 400);
        eq(post(r.port(), good("en", "sample")).status(), 200);
        check(r.lastGenerate().get("sample").num() > 40000 && r.lastGenerate().is("text", "Hello there. How are you?"), r.lastGenerate());
    }
}
