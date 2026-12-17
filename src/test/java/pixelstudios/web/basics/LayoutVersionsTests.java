package pixelstudios.web.basics;

import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static testsupport.helpers.Api.built;
import static testsupport.helpers.Api.importAndWait;
import static testsupport.helpers.Api.newReel;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: layout, versions. */
final class LayoutVersionsTests {
    private LayoutVersionsTests() {}

    /** The left menu's layout: project order, moving in and out of folders, empty folders, renaming. */
    static void layout(TestContext ctx) {
        JsonValue a = ok("/api/projects", JsonValue.obj("name", "Layout A", "topic", "t", "site", "kling"));
        JsonValue b = ok("/api/projects", JsonValue.obj("name", "Layout B", "topic", "t", "site", "kling", "folder", "Typed Folder"));
        String aid = a.str("id"), bid = b.str("id");
        check(state().get("folders").contains("Typed Folder"));          // a folder typed in Edit project is kept in the list
        List<String> rest = state().get("projects").strs("id").stream().filter(i -> !i.equals(aid) && !i.equals(bid)).toList();
        JsonValue items = JsonValue.arr(JsonValue.obj("id", bid, "folder", ""), JsonValue.obj("id", aid, "folder", "Typed Folder"));
        for (String i : rest) items.add(JsonValue.obj("id", i, "folder", ""));
        JsonValue lay = JsonValue.obj("folders", JsonValue.arr("Empty One", "Typed Folder"), "items", items);
        ok("/api/projects/layout", lay);
        JsonValue st = state();
        List<String> order = st.get("projects").strs("id");
        eq(order.subList(0, 2), List.of(bid, aid), order);
        check(st.get("projects").byId(bid).str("folder").equals("") && st.get("projects").byId(aid).str("folder").equals("Typed Folder"));
        eq(st.get("folders").list().subList(0, 2), List.of("Empty One", "Typed Folder"), st.get("folders"));   // empty folders stay, in order
        // rename = send the projects with the new name; remove = leave it out
        lay.put("folders", JsonValue.arr("Renamed"));
        lay.get("items").get(1).put("folder", "Renamed");
        ok("/api/projects/layout", lay);
        st = state();
        JsonValue folders = st.get("folders");
        check(!folders.contains("Empty One") && !folders.contains("Typed Folder") && folders.contains("Renamed"), folders);
        eq(st.get("projects").byId(aid).str("folder"), "Renamed");
        eq(Http.call("POST", "/api/projects/layout", JsonValue.obj("folders", JsonValue.arr(), "items", JsonValue.arr(JsonValue.obj("id", "nope", "folder", "")))).status(), 400);
        eq(Http.call("POST", "/api/projects/layout", JsonValue.obj("folders", JsonValue.arr("x".repeat(61)), "items", JsonValue.arr())).status(), 400);
        for (String p : List.of(aid, bid)) testsupport.helpers.Api.delete("/api/projects/" + p);
    }

    private static JsonValue badProject(String key, Object value) {
        return JsonValue.obj("name", "V bad", "topic", "t", "site", "kling", key, value);
    }

    private static Path userFile(TestContext ctx, String file) {
        return ctx.data.resolve(file.startsWith("user-data/") ? file.substring("user-data/".length()) : file);
    }

    private static double duration(Path p) { return Double.parseDouble(Media.probe(p, "format=duration")); }

    private static double soundDuration(Path p) { return Double.parseDouble(Media.probe(p, "stream=duration").lines().toList().get(1)); }

    private static Set<String> set(List<String> l) { return l.stream().collect(Collectors.toSet()); }

    /** Extra crop versions: each clip and the finished video are also made in other shapes. */
    static void versions(TestContext ctx) {
        List<JsonValue> bad = List.of(JsonValue.obj("shape", "round"), JsonValue.obj("shape", "square", "top", 95), JsonValue.obj("shape", "square", "left", 50, "right", 45),
                JsonValue.obj("shape", "square", "name", "x".repeat(41)));
        for (JsonValue b : bad) eq(Http.call("POST", "/api/projects", badProject("crops", JsonValue.arr(b))).status(), 400, b);
        JsonValue five = JsonValue.arr();
        for (int i = 0; i < 5; i++) five.add(JsonValue.obj("shape", "square"));
        eq(Http.call("POST", "/api/projects", badProject("crops", five)).status(), 400);
        eq(Http.call("POST", "/api/projects", badProject("format", "square")).status(), 400, "the project's own shape stays vertical or landscape");
        eq(Http.call("POST", "/api/projects", badProject("crops", JsonValue.arr(JsonValue.obj("shape", "pin", "preset", "Bad Preset!")))).status(), 400);
        JsonValue pp = ok("/api/projects", JsonValue.obj("name", "V presets", "topic", "t", "site", "kling",
                "crops", JsonValue.arr(JsonValue.obj("name", "", "shape", "pin", "preset", "pinterest-pin"), JsonValue.obj("name", "Old TV", "shape", "classic"))));
        eq(pp.get("crops").map(v -> List.of(v.str("name"), v.str("shape"), v.str("preset"))),
                List.of(List.of("Tall 2:3", "pin", "pinterest-pin"), List.of("Old TV", "classic", "")), pp.get("crops"));
        testsupport.helpers.Api.delete("/api/projects/" + pp.str("id"));
        // your own sizes: kept in settings; a version can be made at any even size
        for (JsonValue badSize : List.of(JsonValue.obj("name", "x", "width", 1201, "height", 628), JsonValue.obj("name", "x", "width", 20, "height", 628), JsonValue.obj("name", "", "width", 1200, "height", 628)))
            eq(Http.call("POST", "/api/settings", JsonValue.obj("custom_sizes", JsonValue.arr(badSize))).status(), 400, badSize);
        JsonValue cfg = ok("/api/settings", JsonValue.obj("custom_sizes", JsonValue.arr(JsonValue.obj("name", "Banner", "width", 1600, "height", 400))));
        check(cfg.get("custom_sizes").get(0).get("id").truthy() && state().get("config").get("custom_sizes").get(0).num("width") == 1600, cfg);
        eq(Http.call("POST", "/api/projects", badProject("crops", JsonValue.arr(JsonValue.obj("shape", "custom", "width", 999, "height", 400)))).status(), 400);
        ok("/api/settings", JsonValue.obj("custom_sizes", JsonValue.arr()));
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Versions", "topic", "t", "site", "kling", "format", "vertical",
                "crop", JsonValue.obj("top", 0, "bottom", 8, "left", 0, "right", 0, "lock", false),
                "crops", JsonValue.arr(JsonValue.obj("name", "", "shape", "square", "lock", true, "top", 21.9, "bottom", 21.9, "left", 0, "right", 0),
                        JsonValue.obj("name", "YouTube", "shape", "landscape", "lock", true, "top", 34.2, "bottom", 34.2))));
        JsonValue vs = p.get("crops");
        check(vs.strs("name").equals(List.of("Square 1:1", "YouTube")) && vs.all(v -> v.get("id").truthy()) && vs.get(0).get("lock").isTrue(), vs);
        JsonValue r = newReel(p.str("id"), "Version check", List.of("a", "b"));
        Path tall = Media.makeVideo(ctx.tmp().resolve("v-tall.mp4"), 540, 960, 2, true, 30);
        for (int i = 0; i < 2; i++) importAndWait(r, i, tall);
        JsonValue b = built(r);
        JsonValue fv = JsonValue.obj();
        for (JsonValue v : b.get("final_versions")) fv.put(v.str("id"), v);
        Path sq = userFile(ctx, fv.get(vs.get(0).str("id")).str("file"));
        eq(Media.probe(sq, "stream=width,height").lines().toList().get(0), "1080,1080");
        check(fv.keys().equals(set(vs.strs("id"))) && !b.get("versions_missing").truthy(), b.get("final_versions"));
        Path yt = userFile(ctx, fv.get(vs.get(1).str("id")).str("file"));
        Media.checkSpec(yt, 1920, 1080);
        eq(Http.call("GET", "/" + fv.get(vs.get(0).str("id")).str("file")).status(), 200);
        // a format added later is missing until the next build
        JsonValue more = vs.copy().add(JsonValue.obj("name", "Feed", "shape", "custom", "width", 1600, "height", 400, "preset", "c-s-abc"));
        JsonValue p2 = ok("/api/projects", JsonValue.obj("id", p.str("id"), "crops", more));
        check(p2.get("crops").get(2).num("width") == 1600 && p2.get("crops").get(2).str("shape").equals("custom"), p2.get("crops"));
        String newId = p2.get("crops").get(2).str("id");
        eq(p2.get("crops").strs("id").subList(0, 2), vs.strs("id"), "existing versions keep their ids");
        check(!reel(r.str("id")).get("versions_missing").contains("Feed") && reel(r.str("id")).get("final_stale").isFalse());   // the video already made keeps its formats
        JsonValue first = r;
        r = newReel(p.str("id"), "Versions two");   // a new video gets the new format
        String rid = r.str("id");
        importAndWait(r, 0, ctx.tall);
        b = built(r);
        JsonValue feed = b.get("final_versions").byId(newId);
        Media.checkSpec(userFile(ctx, feed.str("file")), 1600, 400);   // a custom size is made at exactly that size
        exports(ctx, rid, newId);
        // removing a format is for new videos too: one already made keeps its formats (and their files)
        ok("/api/projects", JsonValue.obj("id", p.str("id"), "crops", JsonValue.arr()));
        JsonValue b2 = built(r);
        check(set(b2.get("final_versions").strs("name")).equals(Set.of("Square 1:1", "YouTube", "Feed")) && Files.exists(sq), b2.get("final_versions"));
        siteWatermarks(ctx);
        testsupport.helpers.Api.delete("/api/reels/" + rid);
        testsupport.helpers.Api.delete("/api/reels/" + first.str("id"));
        testsupport.helpers.Api.delete("/api/projects/" + p.str("id"));
    }

    private static JsonValue export(String rid, Object what, Object speed) {
        JsonValue body = JsonValue.obj("what", what);
        if (speed != null) body.put("speed", speed);
        body.put("quiet", true);
        return ok("/api/reels/" + rid + "/export", body);
    }

    /** export: copies to user-data/exports/, never replacing an earlier one; a clip is cropped on the way out. */
    private static void exports(TestContext ctx, String rid, String newId) {
        JsonValue e1 = export(rid, "final", null);
        JsonValue e2 = export(rid, "final", null);
        check(e1.str("file").startsWith("work/exports/") && !e1.str("file").equals(e2.str("file")) && Files.exists(ctx.data.resolve(e2.str("file"))), e1, e2);
        JsonValue ev = export(rid, newId, null);
        check(ev.str("name").contains("Feed"), ev);
        String cid = reel(rid).get("clips").get(0).str("id");
        JsonValue ec = export(rid, "clip:" + cid, null);
        Media.checkSpec(ctx.data.resolve(ec.str("file")), 1080, 1920);
        eq(Http.call("POST", "/api/reels/" + rid + "/export", JsonValue.obj("what", "nope", "quiet", true)).status(), 400);
        // a faster copy (2026-12-01): shorter by the speed, sound too, same encoding, named with its speed; the video stays as built
        double full = duration(ctx.data.resolve(e1.str("file")));
        JsonValue ef = export(rid, "final", 2);
        check(ef.str("name").endsWith("(2x).mp4"), ef);
        Media.checkSpec(ctx.data.resolve(ef.str("file")), 1080, 1920);
        double fast = duration(ctx.data.resolve(ef.str("file")));
        check(Math.abs(fast - full / 2) < 0.15, full, fast);
        double aFast = soundDuration(ctx.data.resolve(ef.str("file")));
        check(Math.abs(aFast - full / 2) < 0.15, full, aFast);
        JsonValue ec2 = export(rid, "clip:" + cid, 1.5);
        check(ec2.str("name").endsWith("(1.5x).mp4"), ec2);
        Media.checkSpec(ctx.data.resolve(ec2.str("file")), 1080, 1920);
        check(Math.abs(duration(ctx.data.resolve(ec2.str("file"))) - duration(ctx.data.resolve(ec.str("file"))) / 1.5) < 0.15);
        JsonValue ev2 = export(rid, newId, 3);
        check(ev2.str("name").contains("Feed") && ev2.str("name").endsWith("(3x).mp4"), ev2);
        check(Math.abs(duration(ctx.data.resolve(reel(rid).str("final"))) - full) < 0.05, "the video itself stays as built");
        // (2026-12-01) any speed 0.25–3, slower too: half speed is twice as long, its sound too (atempo in steps below 0.5)
        JsonValue es = export(rid, "final", 0.5);
        check(es.str("name").endsWith("(0.5x).mp4"), es);
        check(Math.abs(duration(ctx.data.resolve(es.str("file"))) - full * 2) < 0.3, "half speed: twice as long");
        check(Math.abs(soundDuration(ctx.data.resolve(es.str("file"))) - full * 2) < 0.3, "its sound too");
        check(export(rid, "final", 1.35).str("name").endsWith("(1.35x).mp4"));
        for (Object bad : new Object[] {0.2, 4, "2", true})
            eq(Http.call("POST", "/api/reels/" + rid + "/export", JsonValue.obj("what", "final", "speed", bad, "quiet", true)).status(), 400, bad);
        List<String> half = new ArrayList<>();
        for (String name : ctx.data.resolve("work/exports").toFile().list())
            if (name.startsWith(".")) half.add(name);
        check(half.isEmpty(), "no half-made files left");
    }

    /** watermark areas per site: own areas win over the defaults; reset goes back. */
    private static void siteWatermarks(TestContext ctx) {
        JsonValue kap = state().get("sites").byId("kapwing");
        check(kap.get("watermarks").truthy() && !kap.get("watermarks_own").truthy(), kap);
        eq(Http.call("POST", "/api/sites/kapwing/watermarks", JsonValue.obj("areas", JsonValue.arr(JsonValue.obj("x", 90, "y", 0, "w", 20, "h", 5)))).status(), 400);
        ok("/api/sites/kapwing/watermarks", JsonValue.obj("areas", JsonValue.arr(JsonValue.obj("label", "logo", "x", 5, "y", 5, "w", 20, "h", 5))));
        JsonValue k = state().get("sites").byId("kapwing");
        check(k.get("watermarks_own").truthy() && k.get("watermarks").get(0).str("label").equals("logo") && Files.exists(ctx.data.resolve("connections/site-marks/kapwing.json")), k);
        ok("/api/sites/kapwing/watermarks", JsonValue.obj("reset", true));
        check(!state().get("sites").byId("kapwing").get("watermarks_own").truthy());
    }
}
