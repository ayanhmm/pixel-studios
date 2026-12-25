package pixelstudios.web.publishing;

import testsupport.helpers.Api;
import testsupport.helpers.Check;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;
import testsupport.helpers.TempDirs;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** A second studio with only some add-ons, on a copy of the data, and a page of it as Chrome draws it. */
final class Variants {
    private Variants() {}

    /** What to look at while that studio runs: its port, its data folder and its state. */
    interface Look {
        void at(int port, Path data, JsonValue state) throws Exception;
    }

    /** An answer of another studio: the JSON, or the text when it wasn't an object. */
    record Answer(int status, JsonValue body) {
        @Override public String toString() { return status + " " + body; }
    }

    static Answer call(int port, String method, String path, Object body) {
        Api.Other o = Api.callOn(port, method, path, body, 60);
        if (o.status() >= 400) return new Answer(o.status(), o.text().startsWith("{") ? JsonValue.parse(o.text()) : JsonValue.of(o.text()));
        return new Answer(o.status(), o.json());
    }

    static void copy(Path from, Path to) {
        try {
            Files.createDirectories(to.getParent());
            Files.copy(from, to, StandardCopyOption.COPY_ATTRIBUTES, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new AssertionError("cannot copy " + from + ": " + e);
        }
    }

    /**
     * Copy a folder, leaving out every file or folder with one of these names (and, with "*.tmp", every .tmp), and every link
     * that points nowhere. (2026-12-12) Chrome keeps such links in a profile it has open (RunningChromeVersion, SingletonLock…),
     * and copying one failed the whole test.
     */
    static void copyTree(Path from, Path to, String... ignore) {
        Set<String> out = Set.of(ignore);
        try {
            Files.walkFileTree(from, Set.of(java.nio.file.FileVisitOption.FOLLOW_LINKS), Integer.MAX_VALUE, new SimpleFileVisitor<>() {
                private boolean left(Path p) {
                    String n = p.getFileName().toString();
                    return out.contains(n) || (out.contains("*.tmp") && n.endsWith(".tmp"));
                }
                @Override public FileVisitResult preVisitDirectory(Path d, BasicFileAttributes a) throws IOException {
                    if (!d.equals(from) && left(d)) return FileVisitResult.SKIP_SUBTREE;
                    Files.createDirectories(to.resolve(from.relativize(d)));
                    return FileVisitResult.CONTINUE;
                }
                @Override public FileVisitResult visitFile(Path f, BasicFileAttributes a) {
                    if (!left(f) && !nowhere(f)) copy(f, to.resolve(from.relativize(f)));
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            throw new AssertionError("cannot copy " + from + ": " + e);
        }
    }

    /**
     * The studio built (run.sh) with only these publishing platforms (null: no publishing folder at all), beside the agent
     * autopilot, on a copy of the seeded data; look.at(port, data, state) while it runs. The add-ons are copied without
     * their user-data folders: those hold the owner's own files (auto-pilot's chats, its hidden page's Chrome profile).
     */
    static void publishing(TestContext ctx, String name, List<String> platforms, Path seed, Look look) throws Exception {
        Path base = ctx.tmp().resolve("publishing-" + name);
        Path addons = base.resolve("addons"), app = base.resolve("app"), data = base.resolve("data");
        Path real = TestEnvironment.ROOT.resolve("user-additional-features");
        copyTree(real.resolve("agent autopilot"), addons.resolve("agent autopilot"), "user-data");
        if (platforms != null) {
            copyTree(real.resolve("publishing"), addons.resolve("publishing"), "user-accessible-dashboards", "user-data");
            for (String p : platforms)
                copyTree(real.resolve("publishing/user-accessible-dashboards").resolve(p), addons.resolve("publishing/user-accessible-dashboards").resolve(p), "user-data");
        }
        copyApp(app);
        copyTree(seed, data);
        run(ctx, base, data, name + " publishing server start", Map.of("PIXEL_STUDIOS_FAST_SCHEDULE", "1"), look);
    }

    /** The studio built (run.sh) beside the agent autopilot, with or without the watermarks add-on, on this data folder. */
    static void watermarks(TestContext ctx, String name, boolean there, Path data, Look look) throws Exception {
        Path base = ctx.tmp().resolve("watermarks-" + name);
        Path addons = base.resolve("addons"), app = base.resolve("app");
        Path real = TestEnvironment.ROOT.resolve("user-additional-features");
        copyTree(real.resolve("agent autopilot"), addons.resolve("agent autopilot"), "user-data");
        if (there) copyTree(real.resolve("watermarks"), addons.resolve("watermarks"), "user-data");
        copyApp(app);
        run(ctx, base, data, name + " watermarks server start", Map.of(), look);
    }

    /** A link to nothing (or a file that went away since its folder was listed): there's nothing to copy. */
    static boolean nowhere(Path f) {
        return !Files.exists(f);
    }

    private static void copyApp(Path app) {
        copyTree(TestEnvironment.ROOT.resolve("src"), app.resolve("src"));
        copy(TestEnvironment.ROOT.resolve("run.sh"), app.resolve("run.sh"));
        copy(TestEnvironment.ROOT.resolve("run.bat"), app.resolve("run.bat"));
    }

    /** Build the studio in base/app, start it with base/addons on this data, look, stop it, drop the built app. */
    private static void run(TestContext ctx, Path base, Path data, String starting, Map<String, String> more, Look look) throws Exception {
        Path app = base.resolve("app");
        int port = Programs.freePort();
        if (Api.callOn(port, "GET", "/api/state", null).status() != 0) throw new AssertionError("port " + port + " is busy");
        Map<String, String> env = new LinkedHashMap<>();
        env.put("PIXEL_STUDIOS_CLASSES", app.resolve("build/classes").toString());
        env.put("PIXEL_STUDIOS_ADDONS", base.resolve("addons").toString());
        env.put("PIXEL_STUDIOS_APP", TestEnvironment.ROOT.toString());
        env.put("PIXEL_STUDIOS_DATA", data.toString());
        env.put("PIXEL_STUDIOS_PORT", String.valueOf(port));
        env.put("PIXEL_STUDIOS_CONFIGS", ctx.tmp().resolve("configs").toString());
        env.putAll(more);
        ProcessBuilder build = Programs.builder(app.resolve("run.sh"), "--build-only");
        build.environment().putAll(env);
        Programs.Out built = Programs.run(build, 300);
        Check.check(built.code() == 0, "the build failed", built.all());
        Process server = Programs.start(base.resolve("server.log"), env, "java", "-cp", app.resolve("build/classes"), "pixelstudios.app.Main");
        try {
            Api.waitFor(() -> Api.callOn(port, "GET", "/api/state", null).status() == 200 || !server.isAlive(), starting, 120);
            look.at(port, data, Api.callOn(port, "GET", "/api/state", null).json());
        } finally {
            Programs.kill(server);
        }
        TempDirs.remove(app);
    }

    /** A page as headless Chrome draws it (its DOM), or null without Google Chrome. */
    static String pageText(int port, String path) {
        if (!TestEnvironment.chromeThere()) {
            TestEnvironment.skip("pages drawn in Chrome (Google Chrome isn't installed)");
            return null;
        }
        Path prof = TempDirs.make("pixelstudios-chrome-");
        try {
            return Programs.run(Programs.builder(TestEnvironment.CHROME, "--headless=new", "--disable-gpu", "--no-first-run", "--no-default-browser-check",
                    "--user-data-dir=" + prof, "--virtual-time-budget=8000", "--dump-dom", "http://127.0.0.1:" + port + path), 120).stdout();
        } finally {
            TempDirs.remove(prof);
        }
    }
}
