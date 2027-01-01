package pixelstudios.web.connections;

import testsupport.helpers.Api;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Text;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static pixelstudios.web.connections.LocalRun.post;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Test group model_setup (2026-12-30): setting up the models that come with the app. Nothing is fetched from the internet: the
 * setup program is tried on a made-up model from a small server here. Each model's exact versions stand in its README too.
 */
public final class ModelSetupTests {
    private ModelSetupTests() {}

    private static final Path HOSTS = TestEnvironment.ROOT.resolve("user-additional-features/locally hosted models/user-accessible-models");

    static void modelSetup(TestContext ctx) {
        described();
        program(ctx);
        routes();
    }

    /** Every model that comes with the app runs from the app, and says its exact version in its setup and its README. */
    private static void described() {
        List<Path> all;
        try (var s = Files.list(HOSTS)) { all = s.filter(Files::isDirectory).sorted().toList(); } catch (IOException e) { throw new AssertionError(e); }
        check(all.size() >= 10, all);
        Map<Long, String> ports = new TreeMap<>();
        for (Path dir : all) {
            String name = dir.getFileName().toString(), readme = Text.read(dir.resolve("README.md"));
            JsonValue host = Text.json(dir.resolve("pixel-host.json")), setup = host.get("setup");
            check(host.str("start").contains("{hosts}/" + name + "/"), name + " doesn't run from the app: " + host.str("start"));
            eq(ports.put(host.num("port"), name), null, name + "'s port");
            check(!setup.str("version").isEmpty() && !setup.str("licence").isEmpty() && setup.dbl("disk_gb") > 0, name);
            check(readme.contains(setup.str("version")), name + "'s README has another version than its setup: " + setup.str("version"));
            check(readme.contains("setup.py\" " + name), name + "'s README doesn't say how to set it up");
            for (String sum : Text.findAll("\\b[0-9a-f]{64}\\b", setup.toString())) check(name.equals("goonj-voice") || readme.contains(sum), name + "'s README lacks the checksum " + sum);
        }
    }

    private static String sum(byte[] b) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b)); } catch (java.security.NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }

    private static void program(TestContext ctx) {
        byte[] weights = "the weights".repeat(5000).getBytes(StandardCharsets.UTF_8);
        int[] asked = {0};
        HttpServer server;
        try { server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0); } catch (IOException e) { throw new AssertionError(e); }
        server.createContext("/", q -> { asked[0]++; q.sendResponseHeaders(200, weights.length); q.getResponseBody().write(weights); q.close(); });
        server.start();
        try {
            Path app = ctx.tmp().resolve("setup app/hosts"), to = ctx.tmp().resolve("setup models/tiny");
            Text.write(app.resolve("setup.py"), Text.bytes(HOSTS.resolve("setup.py")));
            String at = "http://127.0.0.1:" + server.getAddress().getPort();
            tiny(app, at, sum(weights));
            check(setUp(app, to).stdout().contains("DONE: Tiny 1"));
            check(Files.exists(to.resolve("model/w.bin")) && !Files.exists(to.resolve("model/w.bin.part")));
            int once = asked[0];
            check(setUp(app, to).stdout().contains("already here") && asked[0] == once, "a second setup fetches nothing again");
            Text.write(to.resolve("model/w.bin"), "damaged");
            check(setUp(app, to).code() == 0 && Text.bytes(to.resolve("model/w.bin")).length == weights.length, "a damaged file is fetched again");
            // another version than the one tested: deleted, never used
            tiny(app, at, "0".repeat(64));
            Path other = ctx.tmp().resolve("setup models/other");
            Programs.Out bad = setUp(app, other);
            check(bad.code() != 0 && bad.stdout().contains("checksum is wrong"), bad);
            check(!Files.exists(other.resolve("model/w.bin")) && !Files.exists(other.resolve("model/w.bin.part")));
        } finally { server.stop(0); }
    }

    private static void tiny(Path app, String at, String sum) {
        JsonValue files = JsonValue.arr(JsonValue.obj("from", at, "to", "model", "sha256", JsonValue.obj("w.bin", sum)));
        Text.write(app.resolve("tiny/pixel-host.json"), JsonValue.obj("name", "Tiny", "role", "other", "setup", JsonValue.obj("version", "Tiny 1", "licence", "MIT", "disk_gb", 0.1, "files", files)).toString());
    }

    private static Programs.Out setUp(Path app, Path to) { return Programs.run("python3", app.resolve("setup.py"), "tiny", "--to", to); }

    /** What the studio offers, and what it refuses: nothing is downloaded until the owner has agreed. */
    private static void routes() {
        JsonValue all = Api.get("/api/local-models/setup");
        check(all.get("models").size() >= 10 && all.get("models").list().stream().noneMatch(m -> m.get("there").truthy() || m.get("added").truthy()), all);
        check(all.get("models").find(m -> m.is("name", "hyperframes-render")).is("show_in", "render"), "a renderer is offered on the Renderers page");
        check(all.get("models").find(m -> m.is("name", "embeddinggemma-300m")).is("icon", "/addons/locally-hosted-models/logos/google.png"), "a model comes with its logo");
        check(all.get("models").find(m -> m.is("name", "goonj-voice")).is("icon", ""), "one that has no logo says so");
        for (Object agreed : new Object[]{null, false, "yes", 1}) eq(post("/api/local-models/setup", JsonValue.obj("name", "kokoro-voice", "agreed", agreed)), 400, agreed);
        for (String name : List.of("../kokoro-voice", "", "nope", "kokoro-voice/..")) eq(post("/api/local-models/setup", JsonValue.obj("name", name, "agreed", true)), 404, name);
        eq(post("/api/local-models/setup/stop", JsonValue.obj()), 400);
        check(!Api.get("/api/local-models/setup").get("job").truthy());
    }
}
