package pixelstudios.web.catalog;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

/** A studio of a test's own, beside the main one, on its own data folder: started, used and stopped, as often as asked. */
public final class SecondStudio {
    public final int port = Programs.freePort();
    public final Path data;
    private final Path log, configs;
    private final String what;
    private final Object[] command;
    /** (2027-01-01) More of its environment (the made-up clock, say), set before run. */
    public final java.util.Map<String, String> env = new java.util.LinkedHashMap<>();

    /** name: "variants" gives the folder variants-data and the log variants-server.log. No command: ./run.sh. */
    public SecondStudio(TestContext ctx, String name, String what, Object... command) {
        this.data = ctx.tmp().resolve(name + "-data");
        this.log = ctx.tmp().resolve(name + "-server.log");
        this.configs = ctx.tmp().resolve("configs");
        this.what = what;
        this.command = command.length > 0 ? command : new Object[] {"./run.sh"};
        if (Api.callOn(port, "GET", "/api/state", null).status() != 0) throw new AssertionError("port " + port + " is busy");
    }

    /** Start it, do this, and stop it. */
    public void run(Runnable fn) {
        ProcessBuilder b = Programs.builder(command);
        b.environment().put("PIXEL_STUDIOS_DATA", data.toString());
        b.environment().put("PIXEL_STUDIOS_PORT", String.valueOf(port));
        b.environment().put("PIXEL_STUDIOS_CONFIGS", configs.toString());
        b.environment().putAll(env);
        b.redirectErrorStream(true);
        b.redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()));
        Process proc;
        try {
            proc = b.start();
        } catch (IOException e) {
            throw new AssertionError("could not start the " + what + ": " + e);
        }
        try {
            Api.waitFor(() -> Api.callOn(port, "GET", "/api/state", null).status() == 200 || !proc.isAlive(), what + " start", 120);
            fn.run();
        } finally {
            Programs.kill(proc);
        }
    }

    public Api.Other call(String method, String path) { return call(method, path, null); }

    public Api.Other call(String method, String path, Object body) { return Api.callOn(port, method, path, body); }

    /** The same, waiting this many seconds for the answer (a call that waits for the studio's lock while a voice is saved). */
    public Api.Other call(String method, String path, Object body, int seconds) { return Api.callOn(port, method, path, body, seconds); }

    /** A call that must succeed; its JSON. */
    public JsonValue ok(String method, String path, Object body) {
        Api.Other r = call(method, path, body);
        if (r.status() != 200) throw new AssertionError(path + " -> " + r);
        return r.json();
    }

    /** Every file under the data folder with this name, those outside versions/ first. */
    public List<Path> filesNamed(String name) {
        try (Stream<Path> s = Files.walk(data)) {
            return s.filter(p -> p.getFileName().toString().equals(name))
                    .sorted(java.util.Comparator.comparing((Path p) -> inVersions(p)).thenComparingInt(Path::getNameCount)).toList();
        } catch (IOException e) {
            throw new AssertionError("cannot look through " + data + ": " + e);
        }
    }

    /** Whether the path (inside the data folder) goes through a versions folder. */
    public boolean inVersions(Path p) {
        for (Path part : data.relativize(p))
            if (part.toString().equals("versions")) return true;
        return false;
    }
}
