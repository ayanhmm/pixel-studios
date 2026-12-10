package areas.review_fixes;

import helpers.Api;
import helpers.Ctx;
import helpers.Http;
import helpers.J;

import java.nio.file.Path;
import java.util.List;

import static helpers.Api.ok;
import static helpers.Check.check;
import static helpers.Check.eq;

/** Test groups: rv49, rv51. */
final class Rv49Tests {
    private Rv49Tests() {}

    /**
     * Code review 2026-12-08 #49: a still is taken only of the editor's own stills (a path anywhere else is refused),
     * and an export that leaves out a piece whose file is gone says so.
     */
    static void rv49(Ctx ctx) {
        if (!Api.addonThere("film-editor")) return;
        Path tmp = ctx.tmp();
        Shared.Made made = Shared.feReel(ctx, "rv49", 1);
        String rid = made.r().str("id"), edit = "/api/film-editor/reel/" + rid;
        try {
            Path outside = Shared.png(tmp.resolve("rv49-outside.png"), "green", "64x64");
            for (String bad : List.of(outside.toString(), "../../../../rv49-outside.png", "fr-zzzz.png")) {
                Http.Res d = Http.call("POST", "/api/film-editor/frame", J.obj("reel", rid, "src", J.obj("frame", bad), "t", 0));
                eq(d.status(), 404, bad, d);
            }
            J m = Shared.upload("/api/film-editor/media?reel=" + rid, Shared.png(tmp.resolve("rv49.png"), "red", "400x400"), "rv49.png");
            J media = m.get("media");
            J doc = Api.get(edit).get("doc");
            Rv15Tests.addMedia(doc, media);
            J item = J.obj("id", "it-rv49", "track", Rv15Tests.emptyTrack(doc), "src", J.obj("media", media.str("id")), "name", "RV49 gone", "at", 0.0, "in", 0.0,
                    "len", 1.0, "speed", 1, "volume", 0, "fade_in", 0, "fade_out", 0);
            doc.put("items", doc.get("items").copy().add(item));
            ok(edit, J.obj("doc", doc));
            J e = ok(edit + "/export", J.obj());
            check(!e.has("warning"), e.opt("warning"));
            List<Path> gone = Shared.rglob(ctx.data, media.str("file"));
            eq(gone.size(), 1, gone);
            Shared.unlink(gone.get(0));
            e = ok(edit + "/export", J.obj());
            check(e.has("warning") && e.str("warning").contains("RV49 gone") && e.str("warning").contains("1 piece"), e.opt("warning"));
        } finally {
            Shared.drop(made.r(), made.p());
        }
    }

    /** (code review 2026-12-08 #51) A name cut to length never ends half-way through an emoji: an idea's bin name. */
    static void rv51(Ctx ctx) {
        J a = ok("/api/ideas", J.obj("title", "x".repeat(79) + "🐆 tail", "text", "words"));
        Api.delete("/api/ideas/" + a.str("id"));
        J item = Api.get("/api/bin").get("items").find(x -> x.get("meta").opt("id").is(a.str("id")));
        eq(item.str("name"), "x".repeat(79) + "…", item.str("name").chars().mapToObj(Integer::toHexString).toList());
    }
}
