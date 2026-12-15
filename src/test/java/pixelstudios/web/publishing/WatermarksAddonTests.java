package pixelstudios.web.publishing;

import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.J;
import testsupport.helpers.TempDirs;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;

/** Test group: watermarks_addon. */
final class WatermarksAddonTests {
    private WatermarksAddonTests() {}

    /**
     * 2026-12-04 (owner): the owner's own watermarks are an add-on (watermarks/). Present: stamped on, no warning. Absent:
     * its routes say so, saved watermarks and settings stay as they are, a video set to carry some is built without them and
     * says so until it's built with them or set to carry none, a waiting watermark keeps waiting. Back again: that video
     * needs a rebuild.
     */
    static void watermarksAddon(Ctx ctx) throws Exception {
        check(state().get("addons").any(a -> a.get("id").is("watermarks") && !a.truthy("problem")), state().get("addons"));
        String site = ok("/api/sites", J.obj("name", "Mark maker", "url", "https://marks.example.org/make", "kind", "images")).str("id");
        String mark = ok("/api/watermarks", J.obj("name", "Addon handle", "kind", "text", "text", "@addon", "color", "#ff0000",
                "place", J.obj("x", 50, "y", 50, "size", 8, "opacity", 100))).str("id");
        String waiting = ok("/api/watermarks", J.obj("name", "Addon waiting", "kind", "picture")).str("id");
        ok("/api/watermarks/" + waiting + "/await", J.obj("site", site));
        ok("/api/watermarks/folders", J.obj("name", "Addon folder"));
        J setting = J.obj("marks", J.arr(J.obj("mark", mark)));
        J p = ok("/api/projects", J.obj("name", "Addon marks", "topic", "t", "site", "kling", "format", "vertical", "brand", setting));
        String pid = p.str("id");
        J marked = Api.newReel(pid, "Marked", List.of("a")), plain = Api.newReel(pid, "Plain", List.of("a"));
        String m = marked.str("id"), pl = plain.str("id");
        ok("/api/reels/" + pl, J.obj("brand", J.obj("off", true)));
        for (J r : List.of(marked, plain)) Api.importAndWait(r, 0, ctx.tall);
        String cid = reel(m).get("clips").get(0).str("id");
        ok("/api/reels/" + m + "/clips/" + cid, J.obj("brand", setting));
        for (J r : List.of(marked, plain)) {
            J b = Api.built(r);
            check(!b.has("no_watermark") && !b.has("final_unmarked") && !b.get("build").has("warning"), b.get("build"));
        }
        Map<String, String> folders = new LinkedHashMap<>();
        for (String x : List.of(m, pl)) folders.put(x, reel(x).str("folder"));
        byte[] stamped = WatermarkChecks.area(ctx.data, folders.get(m));
        check(!Arrays.equals(stamped, WatermarkChecks.area(ctx.data, folders.get(pl))), "the watermark should be stamped with the add-on");
        J ex = ok("/api/reels/" + m + "/export", J.obj("what", "clip:" + cid, "quiet", true));
        check(!ex.has("warning"), ex);

        Path data = ctx.tmp().resolve("watermarks-data");
        Variants.copyTree(ctx.data, data, "versions", "bin", "exports", "models", "semantic-index", "*.tmp");
        for (String x : List.of(m, pl)) Api.delete("/api/reels/" + x);
        Api.delete("/api/projects/" + pid);
        for (String w : List.of(mark, waiting)) Api.delete("/api/watermarks/" + w);
        Api.delete("/api/watermarks/folders/Addon%20folder");
        Api.delete("/api/sites/" + site);

        WatermarkChecks c = new WatermarkChecks(ctx, data, site, mark, waiting, setting, pid, m, pl, cid, folders, stamped);
        Variants.watermarks(ctx, "absent", false, data, c::absent);
        Variants.watermarks(ctx, "back", true, data, c::back);
        TempDirs.remove(data);
    }
}
