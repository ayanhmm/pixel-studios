package pixelstudios.web.basics;

import testsupport.helpers.Api;
import testsupport.helpers.Check;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Programs;
import testsupport.helpers.Text;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static testsupport.helpers.Api.callOn;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: examples_kept, tool_only (each starts a second studio of its own). */
final class ExamplesKeptTests {
    private ExamplesKeptTests() {}

    static Map<String, String> env(TestContext ctx, Path data, int port) {
        Map<String, String> env = new LinkedHashMap<>();
        env.put("PIXEL_STUDIOS_DATA", data.toString());
        env.put("PIXEL_STUDIOS_PORT", String.valueOf(port));
        env.put("PIXEL_STUDIOS_CONFIGS", ctx.tmp().resolve("configs").toString());
        return env;
    }

    /** Start a second server, adding to its log, wait for it, do something with it and stop it. */
    static void withServer(Path log, Map<String, String> env, int port, String what, Runnable fn, Object... cmd) {
        ProcessBuilder b = Programs.builder(cmd);
        b.environment().putAll(env);
        b.redirectErrorStream(true);
        b.redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()));
        Process proc = null;
        try {
            proc = b.start();
            Process p = proc;
            Api.waitFor(() -> callOn(port, "GET", "/api/state", null).status() == 200 || !p.isAlive(), what, 120);
            fn.run();
        } catch (IOException e) {
            throw new AssertionError("could not start " + b.command() + ": " + e);
        } finally {
            Programs.kill(proc);
        }
    }

    /**
     * Code review 2026-12-02, fix 1: the example projects are put in once, into an empty projects folder; a restart
     * keeps your changes to them (it used to write them back as shipped on every start).
     */
    static void examplesKept(TestContext ctx) {
        int port = Programs.freePort();
        if (callOn(port, "GET", "/api/state", null).status() != 0) Check.fail("port " + port + " is busy");
        Path data = ctx.tmp().resolve("examples-data");
        Path log = ctx.tmp().resolve("examples-server.log");
        withServer(log, env(ctx, data, port), port, "second server start", () -> {
            JsonValue s = callOn(port, "GET", "/api/state", null).json();
            List<String> ids = s.get("projects").strs("id");
            check(ids.containsAll(Set.of("anime-shorts", "cinematic-nature", "funny-animals")), ids);
            Api.Other a = callOn(port, "POST", "/api/projects", JsonValue.obj("id", "anime-shorts", "description", "TEST mine now"));
            eq(a.status(), 200, a.text());
            a = callOn(port, "DELETE", "/api/projects/funny-animals", null);
            eq(a.status(), 200, a.text());
        }, "./run.sh");
        Path found;   // the file, not versions/settings/settings.json/ (the folder of its saved versions; 2026-12-15, CI walked it first)
        try (Stream<Path> walk = Files.walk(data)) {
            found = walk.filter(p -> p.getFileName().toString().equals("settings.json") && Files.isRegularFile(p)).findFirst().orElseThrow(() -> new AssertionError("no settings.json"));
        } catch (IOException e) {
            throw new AssertionError(e.toString());
        }
        JsonValue settings = Text.json(found);
        check(settings.opt("project_examples").isTrue(), settings);
        withServer(log, env(ctx, data, port), port, "second server start", () -> {
            JsonValue s = callOn(port, "GET", "/api/state", null).json();
            JsonValue anime = s.get("projects").byId("anime-shorts");
            eq(anime.opt("description"), "TEST mine now", anime.opt("description"));
            check(!s.get("projects").strs("id").contains("funny-animals"), "a deleted example project came back");
        }, "./run.sh");
    }

    private static List<String> names(Path dir) {
        String[] n = dir.toFile().list();
        return n == null ? List.of() : Stream.of(n).sorted().toList();
    }

    /**
     * 2026-12-03 (owner): an add-on on its own (start.sh: PIXEL_STUDIOS_TOOL) keeps only what it uses in its user-data/:
     * settings at start; a saved voice adds media/ and versions/; no example projects, captions, guides or downloads/.
     */
    static void toolOnly(TestContext ctx) {
        int port = Programs.freePort();
        if (callOn(port, "GET", "/api/state", null).status() != 0) Check.fail("port " + port + " is busy");
        Path data = ctx.tmp().resolve("tool-data");
        Map<String, String> env = env(ctx, data, port);
        env.put("PIXEL_STUDIOS_TOOL", "voice-studio");
        withServer(ctx.tmp().resolve("tool-server.log"), env, port, "tool-only server start", () -> {
            eq(names(data), List.of("settings"), names(data));
            Path wav = ctx.tmp().resolve("tool-tone.wav");
            Media.ffmpeg("-f", "lavfi", "-i", "sine=frequency=220:duration=1", wav);
            Http.Res up = Http.send("http://127.0.0.1:" + port + "/api/voice-studio/piece", "POST", Text.bytes(wav), Map.of("X-Filename", "tone.wav"), 60);
            check(up.status() < 400, up);
            JsonValue piece = up.json();
            Api.Other saved = callOn(port, "POST", "/api/voice-studio/save", JsonValue.obj("plan", JsonValue.obj("pieces", JsonValue.arr(JsonValue.obj("piece", piece.get("id")))), "name", "Tone", "tags", JsonValue.arr()));
            check(saved.status() == 200 && saved.json().get("audio").str("name").equals("Tone"), saved.status(), saved.text());
            eq(names(data), List.of("media", "settings", "versions"), names(data));
            check(names(data.resolve("media/.uploads")).isEmpty(), "an upload part was left");
        }, "java", "-cp", TestEnvironment.classes(), "pixelstudios.app.Main");
    }
}
