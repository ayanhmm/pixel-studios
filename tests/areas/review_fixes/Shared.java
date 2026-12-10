package areas.review_fixes;

import helpers.Api;
import helpers.Ctx;
import helpers.Fixtures;
import helpers.Http;
import helpers.J;
import helpers.Media;
import helpers.Proc;
import helpers.Text;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.stream.Stream;

import static helpers.Api.ok;
import static helpers.Api.state;
import static helpers.Check.check;
import static helpers.Check.eq;

/** What several of the review fixes groups use. */
final class Shared {
    private Shared() {}

    /** The status of a POST with this JSON body. */
    static int post(String path, Object body) { return Http.call("POST", path, body).status(); }

    /** POST these bytes as an upload with this file name. */
    static Http.Res send(String path, byte[] data, String filename) {
        return Http.raw("POST", path, data, Map.of("X-Filename", filename));
    }

    /** n copies of one item (Python's [x] * n). */
    static List<Object> times(Object x, int n) { return new ArrayList<>(Collections.nCopies(n, x)); }

    /** A new vertical project on kling, with any further name/value pairs. */
    static J project(String name, Object... more) {
        J b = J.obj("name", name, "topic", "t", "site", "kling", "format", "vertical");
        for (int i = 0; i < more.length; i += 2) b.put((String) more[i], more[i + 1]);
        return ok("/api/projects", b);
    }

    static void deleteReel(J r) { Api.delete("/api/reels/" + r.str("id")); }
    static void deleteProject(J p) { Api.delete("/api/projects/" + p.str("id")); }

    static void drop(J r, J p) {
        deleteReel(r);
        deleteProject(p);
    }

    /** The "id" of every item. */
    static List<String> ids(J list) { return list.strs("id"); }

    static Path png(Path path, String colour, String size) {
        Proc.must("ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=" + colour + ":s=" + size, "-frames:v", "1", path);
        return path;
    }

    static Path png(Path path, String colour) { return png(path, colour, "64x64"); }

    /** A short test tone in a sound file. */
    static Path sine(Path path, String source) {
        Proc.must("ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", source, path);
        return path;
    }

    /** The first entry in Recently deleted that matches, or NULL. */
    static J binItem(Predicate<J> p) { return Api.get("/api/bin").get("items").findOrNull(p); }

    static J restore(String binId) { return ok("/api/bin/restore", J.obj("ids", J.arr(binId))); }

    /** An uploaded sound's or picture's record: the answer, or what it holds under this name. */
    static J under(J answer, String key) { return answer.truthy(key) ? answer.get(key) : answer; }

    /** A stand-in model and the folder it runs in. */
    record Model(J m, Path folder) {}

    static Model standIn(Ctx ctx, String folderName, String role) { return standIn(ctx, folderName, role, J.obj()); }

    /** A stand-in model on this Mac (STAND_IN_HOST) in models/<folderName>, registered with this role. */
    static Model standIn(Ctx ctx, String folderName, String role, J extra) {
        int port = Proc.freePort();
        Path folder = ctx.data.resolve("models").resolve(folderName);
        Text.write(folder.resolve("serve.py"), Fixtures.standInHost());
        String python = Proc.must("python3", "-c", "import sys; print(sys.executable)").stdout().strip();
        J body = J.obj("name", "TEST " + folderName, "role", role, "type", "service", "start", python + " serve.py --port {port}",
                "port", port, "health", "/health", "idle_minutes", 10, "start_timeout", 30, "folder", folderName);
        for (String k : extra.keys()) body.put(k, extra.get(k));
        return new Model(ok("/api/local-models", body), folder);
    }

    /** A project and a video of it. */
    record Made(J p, J r) {}

    /** A video with n scenes, each with the tall test video. */
    static Made feReel(Ctx ctx, String name, int n) {
        J p = project("TEST " + name);
        J r = Api.newReel(p.str("id"), "TEST " + name + " v", List.of("a", "b", "c", "d").subList(0, n));
        for (int i = 0; i < n; i++) Api.importAndWait(r, i, ctx.tall);
        return new Made(p, r);
    }

    /** A built vertical video in its own project, linked to the given accounts. */
    static Made publishVideo(Ctx ctx, String title, List<String> instagram, List<String> youtube) {
        J p = project("TEST " + title);
        Api.link(p.str("id"), instagram, youtube);
        J r = Api.newReel(p.str("id"), title, List.of("a"));
        Path video = ctx.tmp().resolve("rv-" + Math.floorMod(title.hashCode(), 1_000_000) + ".mp4");
        Api.importAndWait(r, 0, Media.makeVideo(video, 540, 960, 4, true, 30));   // (Instagram: 3 s or more)
        Api.built(r);
        return new Made(p, r);
    }

    /** The Instagram account the publishing checks use: made once. */
    static String rvIg(Ctx ctx) {
        if (ctx.str("rv_ig") == null)
            ctx.kept.put("rv_ig", ctx.str("ig_main") != null ? ctx.str("ig_main") : Api.igAccount("RV main", "777").str("id"));
        return ctx.str("rv_ig");
    }

    /** The time this many seconds from now, as the page sends it. */
    static String at(int seconds) {
        return OffsetDateTime.now(ZoneOffset.UTC).plusSeconds(seconds).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx"));
    }

    /** A call made while the test goes on. */
    static final class Background<T> {
        private final AtomicReference<T> got = new AtomicReference<>();
        private final AtomicReference<Throwable> wrong = new AtomicReference<>();
        private final Thread thread;

        Background(Supplier<T> work) {
            thread = new Thread(() -> {
                try {
                    got.set(work.get());
                } catch (Throwable e) {
                    wrong.set(e);
                }
            });
            thread.setDaemon(true);
            thread.start();
        }

        boolean alive() { return thread.isAlive(); }

        void join(int seconds) {
            try {
                thread.join(seconds * 1000L);
            } catch (InterruptedException e) {
                throw new AssertionError("interrupted");
            }
        }

        /** What it answered; fails when it didn't. */
        T result() {
            T v = got.get();
            if (v == null) throw new AssertionError("the call in the background gave no answer: " + wrong.get());
            return v;
        }
    }

    /** Every file or folder anywhere under dir whose path ends with this (Python's rglob of a name). */
    static List<Path> rglob(Path dir, String name) {
        Path end = Path.of(name);
        try (Stream<Path> s = Files.walk(dir)) {
            return s.filter(p -> !p.equals(dir) && dir.relativize(p).endsWith(end)).toList();
        } catch (IOException e) {
            throw new AssertionError("cannot look through " + dir + ": " + e);
        }
    }

    static void unlink(Path p) {
        try {
            Files.delete(p);
        } catch (IOException e) {
            throw new AssertionError("cannot delete " + p + ": " + e);
        }
    }

    static void mkdirs(Path p) {
        try {
            Files.createDirectories(p);
        } catch (IOException e) {
            throw new AssertionError("cannot make " + p + ": " + e);
        }
    }

    /** Each of these bodies is refused (400). */
    static void refused(String path, List<?> bodies) {
        for (Object bad : bodies) eq(post(path, bad), 400, J.of(bad));
    }

    static J projectNow(String pid) { return state().get("projects").byId(pid); }

    static J upload(String path, Path file, String filename) {
        Http.Res r = send(path, Text.bytes(file), filename);
        check(r.status() == 200, path, r);
        return r.json();
    }
}
