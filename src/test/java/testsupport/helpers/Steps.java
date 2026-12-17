package testsupport.helpers;

import static testsupport.helpers.Steps.times;
import static testsupport.helpers.Steps.refused;
import static testsupport.helpers.Steps.projectNow;
import static testsupport.helpers.Steps.post;
import static testsupport.helpers.Api.reel;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Fixtures;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Programs;
import testsupport.helpers.Text;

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

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** What several of the review fixes groups use. */
public final class Steps {
    private Steps() {}

    /** The status of a POST with this JSON body. */
    public static int post(String path, Object body) { return Http.call("POST", path, body).status(); }

    /** POST these bytes as an upload with this file name. */
    public static Http.Res send(String path, byte[] data, String filename) {
        return Http.raw("POST", path, data, Map.of("X-Filename", filename));
    }

    /** n copies of one item (Python's [x] * n). */
    public static List<Object> times(Object x, int n) { return new ArrayList<>(Collections.nCopies(n, x)); }

    /** A new vertical project on kling, with any further name/value pairs. */
    public static JsonValue project(String name, Object... more) {
        JsonValue b = JsonValue.obj("name", name, "topic", "t", "site", "kling", "format", "vertical");
        for (int i = 0; i < more.length; i += 2) b.put((String) more[i], more[i + 1]);
        return ok("/api/projects", b);
    }

    public static void deleteReel(JsonValue r) { Api.delete("/api/reels/" + r.str("id")); }
    public static void deleteProject(JsonValue p) { Api.delete("/api/projects/" + p.str("id")); }

    public static void drop(JsonValue r, JsonValue p) {
        deleteReel(r);
        deleteProject(p);
    }

    /** The "id" of every item. */
    public static List<String> ids(JsonValue list) { return list.strs("id"); }

    public static Path png(Path path, String colour, String size) {
        Programs.must("ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=" + colour + ":s=" + size, "-frames:v", "1", path);
        return path;
    }

    public static Path png(Path path, String colour) { return png(path, colour, "64x64"); }

    /** A short test tone in a sound file. */
    public static Path sine(Path path, String source) {
        Programs.must("ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", source, path);
        return path;
    }

    /** The first entry in Recently deleted that matches, or NULL. */
    public static JsonValue binItem(Predicate<JsonValue> p) { return Api.get("/api/bin").get("items").findOrNull(p); }

    public static JsonValue restore(String binId) { return ok("/api/bin/restore", JsonValue.obj("ids", JsonValue.arr(binId))); }

    /** An uploaded sound's or picture's record: the answer, or what it holds under this name. */
    public static JsonValue under(JsonValue answer, String key) { return answer.truthy(key) ? answer.get(key) : answer; }

    /** A stand-in model and the folder it runs in. */
    public record Model(JsonValue m, Path folder) {}

    public static Model standIn(TestContext ctx, String folderName, String role) { return standIn(ctx, folderName, role, JsonValue.obj()); }

    /** A stand-in model on this Mac (STAND_IN_HOST) in models/<folderName>, registered with this role. */
    public static Model standIn(TestContext ctx, String folderName, String role, JsonValue extra) {
        int port = Programs.freePort();
        Path folder = ctx.data.resolve("models").resolve(folderName);
        Text.write(folder.resolve("serve.py"), Fixtures.standInHost());
        String python = Programs.must("python3", "-c", "import sys; print(sys.executable)").stdout().strip();
        JsonValue body = JsonValue.obj("name", "TEST " + folderName, "role", role, "type", "service", "start", python + " serve.py --port {port}",
                "port", port, "health", "/health", "idle_minutes", 10, "start_timeout", 30, "folder", folderName);
        for (String k : extra.keys()) body.put(k, extra.get(k));
        return new Model(ok("/api/local-models", body), folder);
    }

    /** A project and a video of it. */
    public record Made(JsonValue p, JsonValue r) {}

    /** A video with n scenes, each with the tall test video. */
    public static Made feReel(TestContext ctx, String name, int n) {
        JsonValue p = project("TEST " + name);
        JsonValue r = Api.newReel(p.str("id"), "TEST " + name + " v", List.of("a", "b", "c", "d").subList(0, n));
        for (int i = 0; i < n; i++) Api.importAndWait(r, i, ctx.tall);
        return new Made(p, r);
    }

    /** A built vertical video in its own project, linked to the given accounts. */
    public static Made publishVideo(TestContext ctx, String title, List<String> instagram, List<String> youtube) {
        JsonValue p = project("TEST " + title);
        Api.link(p.str("id"), instagram, youtube);
        JsonValue r = Api.newReel(p.str("id"), title, List.of("a"));
        Path video = ctx.tmp().resolve("rv-" + Math.floorMod(title.hashCode(), 1_000_000) + ".mp4");
        Api.importAndWait(r, 0, Media.makeVideo(video, 540, 960, 4, true, 30));   // (Instagram: 3 s or more)
        Api.built(r);
        return new Made(p, r);
    }

    /** The Instagram account the publishing checks use: made once. */
    public static String rvIg(TestContext ctx) {
        if (ctx.str("rv_ig") == null)
            ctx.kept.put("rv_ig", ctx.str("ig_main") != null ? ctx.str("ig_main") : Api.igAccount("RV main", "777").str("id"));
        return ctx.str("rv_ig");
    }

    /** The time this many seconds from now, as the page sends it. */
    public static String at(int seconds) {
        return OffsetDateTime.now(ZoneOffset.UTC).plusSeconds(seconds).format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssxxx"));
    }

    /** A call made while the test goes on. */
    public static final class Background<T> {
        private final AtomicReference<T> got = new AtomicReference<>();
        private final AtomicReference<Throwable> wrong = new AtomicReference<>();
        private final Thread thread;

        public Background(Supplier<T> work) {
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

        public boolean alive() { return thread.isAlive(); }

        public void join(int seconds) {
            try {
                thread.join(seconds * 1000L);
            } catch (InterruptedException e) {
                throw new AssertionError("interrupted");
            }
        }

        /** What it answered; fails when it didn't. */
        public T result() {
            T v = got.get();
            if (v == null) throw new AssertionError("the call in the background gave no answer: " + wrong.get());
            return v;
        }
    }

    /** Every file or folder anywhere under dir whose path ends with this (Python's rglob of a name). */
    public static List<Path> rglob(Path dir, String name) {
        Path end = Path.of(name);
        try (Stream<Path> s = Files.walk(dir)) {
            return s.filter(p -> !p.equals(dir) && dir.relativize(p).endsWith(end)).toList();
        } catch (IOException e) {
            throw new AssertionError("cannot look through " + dir + ": " + e);
        }
    }

    public static void unlink(Path p) {
        try {
            Files.delete(p);
        } catch (IOException e) {
            throw new AssertionError("cannot delete " + p + ": " + e);
        }
    }

    public static void mkdirs(Path p) {
        try {
            Files.createDirectories(p);
        } catch (IOException e) {
            throw new AssertionError("cannot make " + p + ": " + e);
        }
    }

    /** Each of these bodies is refused (400). */
    public static void refused(String path, List<?> bodies) {
        for (Object bad : bodies) eq(post(path, bad), 400, JsonValue.of(bad));
    }

    public static JsonValue projectNow(String pid) { return state().get("projects").byId(pid); }

    public static JsonValue upload(String path, Path file, String filename) {
        Http.Res r = send(path, Text.bytes(file), filename);
        check(r.status() == 200, path, r);
        return r.json();
    }

    /** A one-pixel picture, as a model's poster. */
    public static final String POSTER = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==";
    public static JsonValue layer(String key, JsonValue value) { return JsonValue.obj("images", JsonValue.obj("layers", JsonValue.obj(key, value))); }
    public static JsonValue chr(JsonValue one) { return JsonValue.obj("characters", JsonValue.arr(one)); }
    public static JsonValue thing(JsonValue one) { return JsonValue.obj("things", JsonValue.obj("items", JsonValue.arr(one))); }
    public static JsonValue point(int x, int y) { return JsonValue.obj("x", x, "y", y); }
    public static void refusedCasts(String tid, List<JsonValue> casts) {
        for (JsonValue bad : casts) eq(post("/api/templates", JsonValue.obj("id", tid, "cast", bad)), 400, bad);
    }
    public static JsonValue layers(String key, JsonValue value) { return JsonValue.obj("layers", JsonValue.obj(key, value)); }
    public static JsonValue caption(String name) { return JsonValue.obj("kind", "caption", "name", name, "text", "x"); }
    public static Http.Res from(String origin, String name) {
        return Http.call("POST", "/api/library", caption(name), Map.of("Origin", origin));
    }
    /** One more file in the edit. */
    public static void addMedia(JsonValue doc, JsonValue media) {
        JsonValue all = doc.truthy("media") ? doc.get("media") : JsonValue.arr();
        doc.put("media", all.copy().add(media));
    }
    /** The first video track with nothing on it. */
    public static String emptyTrack(JsonValue doc) {
        return doc.get("tracks").find(t -> t.str("kind").equals("video") && !doc.get("items").any(x -> x.str("track").equals(t.str("id")))).str("id");
    }
    /** The colour (red, green, blue) of one point of the frame at this time. */
    public static int[] pixel(Path video, double t, double fx, double fy) {
        int w = 1080, h = 1920;
        byte[] raw = Programs.run("ffmpeg", "-v", "error", "-ss", t, "-i", video, "-frames:v", "1", "-f", "rawvideo", "-pix_fmt", "rgb24", "-").stdoutBytes();
        int i = ((int) (fy * h) * w + (int) (fx * w)) * 3;
        check(raw.length >= i + 3, "no frame", video, raw.length);
        return new int[] {raw[i] & 255, raw[i + 1] & 255, raw[i + 2] & 255};
    }
    /** Put a file on an empty track with these settings, export, and give the exported file. */
    public static Path place(TestContext ctx, JsonValue r, JsonValue media, JsonValue item) {
        String edit = "/api/film-editor/reel/" + r.str("id");
        JsonValue doc = Api.get(edit).get("doc");
        addMedia(doc, media);
        JsonValue it = JsonValue.obj("id", "it-rvtest", "track", emptyTrack(doc), "src", JsonValue.obj("media", media.str("id")), "name", "rv", "at", 0.0, "in", 0.0, "len", 1.5, "speed", 1, "volume", 0,
                "fade_in", 0, "fade_out", 0);
        for (String k : item.keys()) it.put(k, item.get(k));
        doc.put("items", doc.get("items").copy().add(it));
        ok(edit, JsonValue.obj("doc", doc));
        JsonValue e = ok(edit + "/export", JsonValue.obj());
        return ctx.data.resolve(e.has("file") ? e.str("file") : reel(r.str("id")).get("post").str("file"));
    }
}
