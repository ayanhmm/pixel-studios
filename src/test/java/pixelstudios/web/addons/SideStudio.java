package pixelstudios.web.addons;

import testsupport.helpers.Api;
import testsupport.helpers.Check;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;

import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** A second studio beside the one under test (its own add-ons folder, data and port). */
public final class SideStudio implements AutoCloseable {
    final int port;
    public final Process process;

    private SideStudio(int port, Process process) {
        this.port = port;
        this.process = process;
    }

    /** A free port, checked to be quiet. */
    public static int quietPort() {
        int port = Programs.freePort();
        Check.check(Api.callOn(port, "GET", "/api/state", null).status() == 0, "port " + port + " is busy");
        return port;
    }

    /** The environment of a second studio: its data, port, add-ons folder and the test's own configs (the stand-ins' addresses). */
    public static Map<String, String> env(TestContext ctx, Path data, int port, Path addons) {
        Map<String, String> env = new LinkedHashMap<>();
        env.put("PIXEL_STUDIOS_ADDONS", addons.toString());
        env.put("PIXEL_STUDIOS_DATA", data.toString());
        env.put("PIXEL_STUDIOS_PORT", String.valueOf(port));
        env.put("PIXEL_STUDIOS_CONFIGS", ctx.tmp().resolve("configs").toString());
        return env;
    }

    /** A copy of the app's source in this folder, built (run.sh) with that environment's add-ons. Adds to env. */
    public static void build(Path app, Map<String, String> env) {
        Support.mkdirs(app);
        Support.copyTree(TestEnvironment.ROOT.resolve("src"), app.resolve("src"));
        Support.copy(TestEnvironment.ROOT.resolve("run.sh"), app.resolve("run.sh"));
        Support.copy(TestEnvironment.ROOT.resolve("run.bat"), app.resolve("run.bat"));
        env.put("PIXEL_STUDIOS_CLASSES", app.resolve("build/classes").toString());
        env.put("PIXEL_STUDIOS_APP", TestEnvironment.ROOT.toString());
        compile(app, env);
    }

    public static void compile(Path app, Map<String, String> env) {
        ProcessBuilder b = Programs.builder(app.resolve("run.sh"), "--build-only");
        b.environment().putAll(env);
        Programs.Out r = Programs.run(b, 300);
        Check.check(r.code() == 0, "the build failed", Support.tail(r.all(), 1500));
    }

    /** Start the built studio and wait until it answers (or has stopped). */
    public static SideStudio start(String classes, Map<String, String> env, Path log, int port, String what) {
        SideStudio s = new SideStudio(port, Programs.start(log, env, "java", "-cp", classes, "pixelstudios.app.Main"));
        try {
            Api.waitFor(() -> s.call("GET", "/api/state", null).status() == 200 || !s.process.isAlive(), what, 120);
        } catch (Throwable e) {
            s.close();
            throw e;
        }
        return s;
    }

    public Api.Other call(String method, String path, Object body) { return Api.callOn(port, method, path, body); }

    /** The answer's JSON, also when it was an error (whose text is cut short, but these are short). */
    static JsonValue json(Api.Other a) { return a.status() >= 400 ? JsonValue.parse(a.text()) : a.json(); }

    public JsonValue state() { return call("GET", "/api/state", null).json(); }

    @Override public void close() { Programs.kill(process); }
}
