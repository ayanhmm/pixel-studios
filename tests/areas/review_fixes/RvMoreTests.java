package areas.review_fixes;

import helpers.Api;
import helpers.Ctx;
import helpers.Http;
import helpers.J;
import helpers.Media;
import helpers.Text;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static areas.review_fixes.Rv32Tests.POSTER;
import static helpers.Api.ok;
import static helpers.Check.check;
import static helpers.Check.eq;

/** Test group: rv_more. */
final class RvMoreTests {
    private RvMoreTests() {}

    /** The entry in Recently deleted whose name has this in it, or NULL. */
    private static J binNamed(String part) { return Shared.binItem(x -> x.str("name").contains(part)); }

    private static List<String> firstBinNames() {
        return Api.get("/api/bin").get("items").strs("name").stream().limit(8).toList();
    }

    /**
     * Code review 2026-12-08: the fixes first checked only by reading. #7: a watermark's replaced picture, the film
     * editor's Start over and a remade 3D model go to Recently deleted and come back from there; #13: one export at a
     * time per video, and opening the editor meanwhile leaves the export's progress alone.
     */
    static void rvMore(Ctx ctx) {
        if (Api.addonThere("watermarks")) watermark(ctx);
        if (Api.addonThere("film-editor")) filmEditor(ctx);
        Path glb = Media.testGlb(ctx);
        if (glb != null && Api.addonThere("3d-player")) model(ctx, glb);
    }

    private static void watermark(Ctx ctx) {
        J wm = ok("/api/watermarks", J.obj("name", "RVM mark", "kind", "picture"));
        List<String> pics = new ArrayList<>();
        for (String c : List.of("red", "blue")) {
            Path pic = Shared.png(ctx.tmp().resolve("rvm-" + c + ".png"), c, "120x60");
            pics.add(Shared.upload("/api/watermarks/" + wm.str("id") + "/image", pic, "m.png").str("image"));
        }
        check(!Files.exists(ctx.data.resolve(pics.get(0))) && Files.exists(ctx.data.resolve(pics.get(1))));
        J it = binNamed("Earlier picture of the watermark “RVM mark”");
        check(it.truthy(), firstBinNames());
        Shared.restore(it.str("id"));
        check(Files.exists(ctx.data.resolve(pics.get(0))), pics.get(0));
        Api.delete("/api/watermarks/" + wm.str("id"));
    }

    private static void filmEditor(Ctx ctx) {
        Shared.Made made = Shared.feReel(ctx, "rvm", 2);
        String rid = made.r().str("id"), edit = "/api/film-editor/reel/" + rid;
        try {
            J doc = Api.get(edit).get("doc");
            doc.put("name", "RVM edit kept");
            ok(edit, J.obj("doc", doc));
            Api.delete(edit);   // ↺ Start over
            check(!Api.get(edit).get("doc").opt("name").is("RVM edit kept"));
            J it = binNamed("Post production edit of “TEST rvm v”");
            check(it.truthy(), firstBinNames());
            Shared.restore(it.str("id"));
            check(Api.get(edit).get("doc").opt("name").is("RVM edit kept"));
            // #13: a second export (or a save) while one runs is refused; opening the editor leaves its progress
            var first = new Shared.Background<>(() -> Http.call("POST", edit + "/export", J.obj()));
            String progress = "/api/film-editor/progress/" + Text.quote("reel:" + rid);
            Api.waitFor(() -> !state(progress).equals("idle") || !first.alive(), "export under way", 60);
            check(first.alive(), "the export ended before it could be checked");
            Http.Res second = Http.call("POST", edit + "/export", J.obj());
            Http.Res save = Http.call("POST", edit + "/save", J.obj("name", "RVM save"));
            Api.get(edit);
            String still = state(progress);
            first.join(180);
            check(second.status() == 409 && save.status() == 409, second, save);
            check(!still.equals("idle") || first.result().status() == 200, still);
            eq(first.result().status(), 200, first.result());
        } finally {
            Shared.drop(made.r(), made.p());
        }
    }

    /** What the editor's progress says; "idle" when it says nothing. */
    private static String state(String progress) {
        J p = Api.get(progress);
        return p.has("state") ? p.str("state") : "idle";
    }

    private static void model(Ctx ctx, Path glb) {
        J up = Api.okRaw("/api/3d-player/upload?name=RVM", glb);
        J im = ok("/api/3d-player/models", J.obj("name", "RVM model", "file", up.str("file"), "poster", POSTER));
        J up2 = Api.okRaw("/api/3d-player/upload?name=RVM2", glb);
        J im2 = ok("/api/3d-player/models", J.obj("id", im.str("id"), "name", "RVM model", "file", up2.str("file"), "poster", POSTER));
        check(im2.str("model").equals(up2.str("file")) && !Files.exists(ctx.data.resolve(up.str("file"))) && !Files.exists(ctx.data.resolve(im.str("url"))));
        J it = binNamed("Earlier 3D model of “RVM model”");
        check(it.truthy() && it.get("files").size() == 2, it);
        Api.delete("/api/images/" + im.str("id"));
    }
}
