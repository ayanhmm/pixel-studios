package pixelstudios.web.publishing;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Text;
import testsupport.helpers.standins.FakeCommons;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.zip.ZipFile;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** What watermarks_addon looks at in a studio without the add-on, and then with it back. */
final class WatermarkChecks {
    private static final String NO_WATERMARKS = "Watermarks cannot connect. Ask the administrator.";

    private final TestContext ctx;
    private final Path data;
    private final String site, mark, waiting, pid, marked, plain, cid;
    private final JsonValue setting;
    private final Map<String, String> folders;
    private final byte[] stamped;

    WatermarkChecks(TestContext ctx, Path data, String site, String mark, String waiting, JsonValue setting, String pid, String marked, String plain, String cid,
                    Map<String, String> folders, byte[] stamped) {
        this.ctx = ctx;
        this.data = data;
        this.site = site;
        this.mark = mark;
        this.waiting = waiting;
        this.setting = setting;
        this.pid = pid;
        this.marked = marked;
        this.plain = plain;
        this.cid = cid;
        this.folders = folders;
        this.stamped = stamped;
    }

    /** The pixels where the watermark goes, in a video's final.mp4. */
    static byte[] area(Path data, String folder) { return Media.region(data.resolve("work/reels/" + folder + "/final.mp4"), 340, 900, 400, 120); }

    private static JsonValue on(int port, String method, String path, Object body) {
        Variants.Answer a = Variants.call(port, method, path, body);
        eq(a.status(), 200, path, a);
        return a.body();
    }

    private static JsonValue on(int port, String path) { return on(port, "GET", path, null); }
    private static JsonValue on(int port, String path, Object body) { return on(port, "POST", path, body); }

    private record Built(JsonValue progress, JsonValue video) {}

    private static Built compile(int port, String rid) {
        on(port, "/api/reels/" + rid + "/build", JsonValue.obj());
        Api.waitFor(() -> List.of("done", "failed").contains(on(port, "/api/reels/" + rid + "/progress").str("state")), "the build", 120);
        JsonValue pg = on(port, "/api/reels/" + rid + "/progress");
        eq(pg.get("state"), "done", pg);
        return new Built(pg, on(port, "/api/reels/" + rid));
    }

    /** Every saved watermark file (by its place under branding/) and what is in it. */
    private Map<String, String> savedFiles() {
        Path d = data.resolve("branding");
        Map<String, String> out = new LinkedHashMap<>();
        try (Stream<Path> s = Files.walk(d)) {
            s.filter(f -> Files.isRegularFile(f) && d.relativize(f).toString().contains("watermark"))
                    .forEach(f -> out.put(d.relativize(f).toString(), HexFormat.of().formatHex(Text.bytes(f))));
        } catch (IOException e) {
            throw new AssertionError("cannot list " + d + ": " + e);
        }
        return out;
    }

    private JsonValue record(String rid) { return Text.json(data.resolve("work/reels/" + folders.get(rid) + "/reel.json")); }

    private Path markPicture() {
        Path f = ctx.tmp().resolve("mark-picture.png");
        if (!Files.exists(f)) Text.write(f, FakeCommons.PNG);
        return f;
    }

    private record Route(String method, String path, JsonValue body) {}

    void absent(int port, Path data, JsonValue s) throws IOException {
        check(s.get("addons").strs("id").stream().filter(a -> !a.startsWith("autopilot-")).toList().equals(List.of("agent-autopilot")), s.get("addons"));
        check(s.get("watermarks").strs("id").containsAll(List.of(mark, waiting)) && s.get("watermark_folders").is(List.of())
                && s.get("watermark_fonts").is(Api.state().get("watermark_fonts")), s.get("watermarks"), s.get("watermark_fonts"));   // (the fonts this computer has: none off a Mac)
        Map<String, String> before = savedFiles();
        for (Route x : List.of(new Route("GET", "/api/watermarks", null), new Route("POST", "/api/watermarks", JsonValue.obj("name", "x")),
                new Route("POST", "/api/watermarks/" + mark, JsonValue.obj()), new Route("DELETE", "/api/watermarks/" + mark, null),
                new Route("POST", "/api/watermarks/" + waiting + "/await", JsonValue.obj("site", site)),
                new Route("POST", "/api/watermarks/" + waiting + "/cancel", JsonValue.obj()), new Route("POST", "/api/watermarks/folders", JsonValue.obj("name", "x")),
                new Route("DELETE", "/api/watermarks/folders/Addon%20folder", null))) {
            Variants.Answer a = Variants.call(port, x.method(), x.path(), x.body());
            check(a.status() == 404 && a.body().is(JsonValue.obj("error", NO_WATERMARKS)), x.method(), x.path(), a);
        }
        Http.Res up = Http.send("http://127.0.0.1:" + port + "/api/watermarks/" + waiting + "/image", "POST",
                new byte[] {(byte) 0x89, 'P', 'N', 'G'}, Map.of("Content-Type", "image/png", "X-Filename", "a.png"), 5);
        check(up.status() >= 400, "the picture upload was answered", up);
        check(up.status() == 404 && up.json().is(JsonValue.obj("error", NO_WATERMARKS)), up);
        eq(Api.callOn(port, "GET", "/addons/watermarks/page/watermarks.js", null).status(), 404);
        // a picture downloaded from the site a watermark waits on: it keeps waiting
        Path inbox = data.resolve("downloads");
        Path dropped = Text.write(inbox.resolve("for-the-mark.png"), Text.bytes(markPicture()));
        Media.tag(dropped, "https://marks.example.org/x.png", "https://marks.example.org/make");
        long scans = on(port, "/api/watcher").num("scans");
        Api.waitFor(() -> on(port, "/api/watcher").num("scans") >= scans + 4, "the watcher", 60);
        JsonValue w = on(port, "/api/state").get("watermarks").byId(waiting);
        check(w.get("waiting").get("site").is(site) && !w.get("image").truthy() && Files.exists(dropped), w);
        // settings saved meanwhile stay
        eq(on(port, "/api/projects", JsonValue.obj("id", pid, "name", "Addon marks renamed")).get("brand"), setting);
        check(on(port, "/api/reels/" + marked, JsonValue.obj("title", "Marked renamed")).opt("brand").isNull());
        eq(on(port, "/api/reels/" + marked + "/clips/" + cid, JsonValue.obj("name", "Hook")).get("brand"), setting);
        eq(on(port, "/api/reels/" + plain, JsonValue.obj("title", "Plain renamed")).get("brand"), JsonValue.obj("off", true));
        JsonValue doc = on(port, "/api/reels/" + marked + "/export");
        eq(doc.get("scenes").get(0).get("brand"), setting, doc.get("scenes").get(0));
        JsonValue copy = on(port, "/api/reels", JsonValue.obj("project_id", pid, "title", "Imported", "prompts", JsonValue.arr("a")));
        JsonValue got = on(port, "/api/reels/" + copy.str("id") + "/import",
                JsonValue.obj("doc", JsonValue.obj("format", doc.get("format"), "version", doc.get("version"), "brand", setting), "apply", true));
        eq(on(port, "/api/reels/" + copy.str("id")).get("brand"), setting, got);
        // built anyway, without the watermark, and said so
        Built b = compile(port, marked);
        JsonValue pg = b.progress(), v = b.video();
        check(pg.get("warning").is(v.get("no_watermark")) && v.get("no_watermark").is(v.get("build").get("warning"))
                && v.str("no_watermark").contains(NO_WATERMARKS) && v.str("no_watermark").contains("no watermark"), pg, v.opt("no_watermark"));
        check(v.get("phase").is("ready") && !v.get("final_stale").truthy() && record(marked).get("final_unmarked").isTrue(), v.get("phase"));
        check(!Arrays.equals(area(data, folders.get(marked)), stamped), "nothing is stamped without the add-on");
        JsonValue light = on(port, "/api/outline").get("reels").byId(marked);
        eq(light.get("no_watermark"), v.get("no_watermark"), light);
        for (String what : List.of("final", "clip:" + cid)) {
            JsonValue ex = on(port, "/api/reels/" + marked + "/export", JsonValue.obj("what", what, "quiet", true));
            check(ex.str("warning").contains(NO_WATERMARKS) && Files.exists(data.resolve(ex.str("file"))), ex);
        }
        b = compile(port, plain);
        pg = b.progress();
        v = b.video();
        check(!pg.has("warning") && !v.has("no_watermark") && !record(plain).has("final_unmarked"), v);
        String pcid = v.get("clips").get(0).str("id");
        for (String what : List.of("final", "clip:" + pcid))
            check(!on(port, "/api/reels/" + plain + "/export", JsonValue.obj("what", what, "quiet", true)).has("warning"), what);
        Map<String, List<String>> pages = new LinkedHashMap<>();
        pages.put("/watermarks", List.of(NO_WATERMARKS, "stamped on your videos", "data-rail-group=\"branding\""));   // the Branding menu leads back here
        pages.put("/" + pid + "/" + marked, List.of("This build has no watermark"));
        for (Map.Entry<String, List<String>> e : pages.entrySet()) {
            String shown = Variants.pageText(port, e.getKey());
            if (shown != null)
                for (String words : e.getValue()) check(shown.contains(words), e.getKey(), words);
        }
        // set to carry none: the warning goes; set again: it's back until the video is built with them
        on(port, "/api/reels/" + marked + "/clips/" + cid, JsonValue.obj("brand", JsonValue.obj("off", true)));
        v = on(port, "/api/reels/" + marked, JsonValue.obj("brand", JsonValue.obj("off", true)));
        check(!v.has("no_watermark") && v.get("final_stale").isTrue(), v.opt("no_watermark"));
        on(port, "/api/reels/" + marked + "/clips/" + cid, JsonValue.obj("brand", setting));
        check(on(port, "/api/reels/" + marked).has("no_watermark"));
        v = compile(port, marked).video();
        check(v.has("no_watermark") && !v.get("final_stale").truthy(), v);
        eq(savedFiles().equals(before), true, "saved watermarks changed without the add-on");
        JsonValue z = on(port, "/api/backup/export", JsonValue.obj("projects", JsonValue.arr(pid), "media", false));
        try (ZipFile zip = new ZipFile(data.resolve(z.str("file")).toFile())) {
            check(zip.getEntry("branding/watermarks/" + mark + ".json") != null, "the watermark is not in the backup");
        }
        Files.delete(dropped);
    }

    void back(int port, Path data, JsonValue s) {
        Set<String> on = s.get("addons").filter(a -> !a.truthy("problem") && !a.str("id").startsWith("autopilot-")).stream().map(a -> a.str("id")).collect(Collectors.toSet());
        check(on.equals(Set.of("watermarks", "agent-autopilot")) && s.get("watermark_folders").contains("Addon folder"), s.get("addons"));
        JsonValue v = on(port, "/api/reels/" + marked);
        check(v.get("final_stale").isTrue() && v.get("phase").is("in progress") && v.str("no_watermark").contains("Rebuild"), v.get("phase"), v.opt("no_watermark"));
        eq(on(port, "/api/reels/" + plain).get("phase"), "ready");
        Variants.Answer a = Variants.call(port, "POST", "/api/reels/" + marked + "/export", JsonValue.obj("what", "final", "quiet", true));
        check(a.status() == 400 && a.body().str("error").contains("Rebuild"), a);
        Built b = compile(port, marked);
        JsonValue pg = b.progress();
        v = b.video();
        check(!pg.has("warning") && !v.has("no_watermark") && v.get("phase").is("ready") && !record(marked).has("final_unmarked"), v.opt("no_watermark"));
        check(!Arrays.equals(area(data, folders.get(marked)), area(data, folders.get(plain))), "stamped again");
        Path dropped = Text.write(data.resolve("downloads/for-the-mark-2.png"), Text.bytes(markPicture()));
        Media.tag(dropped, "https://marks.example.org/y.png", "https://marks.example.org/make");
        Api.waitFor(() -> on(port, "/api/state").get("watermarks").byId(waiting).get("image"), "the waiting watermark's picture", 60);
    }
}
