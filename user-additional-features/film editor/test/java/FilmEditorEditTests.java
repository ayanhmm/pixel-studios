package addontests.filmeditor;

import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Api.ok;
import java.util.List;
import java.util.Arrays;
import java.nio.file.Path;
import testsupport.helpers.Steps;
import testsupport.helpers.Media;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Http;
import testsupport.helpers.TestContext;
import testsupport.helpers.Api;

/** Freeze frame, square corners, a remade scene, stills. Test groups: film_freeze_frame, film_square_corners, film_remade_scene, film_stills. */
final class FilmEditorEditTests {
    private FilmEditorEditTests() {}

    /**
     * Code review 2026-12-08 #15: ❄ Freeze frame works on a file brought into a studio video (it read an empty edit,
     * so it always said the file wasn't there).
     */
    static void filmFreezeFrame(TestContext ctx) {
        if (!Api.addonThere("film-editor")) return;
        Steps.Made made = Steps.feReel(ctx, "rv15", 1);
        String rid = made.r().str("id");
        try {
            Path video = Media.makeVideo(ctx.tmp().resolve("rv15.mp4"), 320, 240, 2, true, 30);
            JsonValue media = Steps.upload("/api/film-editor/media?reel=" + rid, video, "rv15.mp4").get("media");
            JsonValue doc = Api.get("/api/film-editor/reel/" + rid).get("doc");
            Steps.addMedia(doc, media);
            ok("/api/film-editor/reel/" + rid, JsonValue.obj("doc", doc));
            JsonValue fr = ok("/api/film-editor/frame", JsonValue.obj("reel", rid, "src", JsonValue.obj("media", media.str("id")), "t", 0.5));
            check(fr.str("frame").startsWith("fr-") && fr.truthy("url"), fr);
        } finally {
            Steps.drop(made.r(), made.p());
        }
    }
    /** Code review 2026-12-08 #17: Corners at 0 % are square in the export, as in the preview (it was 12 % rounded). */
    static void filmSquareCorners(TestContext ctx) {
        if (!Api.addonThere("film-editor")) return;
        Steps.Made made = Steps.feReel(ctx, "rv17", 1);
        try {
            Path pic = Steps.png(ctx.tmp().resolve("rv17.png"), "red", "400x400");
            JsonValue m = Steps.upload("/api/film-editor/media?reel=" + made.r().str("id"), pic, "rv17.png");
            Path out = Steps.place(ctx, made.r(), m.get("media"), JsonValue.obj("box", JsonValue.obj("x", 0.2, "y", 0.2, "w", 0.6, "h", 0.6), "shape", "rounded", "round", 0, "fit", "fill"));
            int[] px = Steps.pixel(out, 0.5, 0.203, 0.2015);   // just inside the box's top-left corner: red when square
            check(px[0] > 180 && px[1] < 80 && px[2] < 80, Arrays.toString(px));
        } finally {
            Steps.drop(made.r(), made.p());
        }
    }
    /**
     * Code review 2026-12-08 #19: a scene remade while the film editor is open: ⬇ Export says the video changed (it
     * used to export something other than the preview, silently).
     */
    static void filmRemadeScene(TestContext ctx) {
        if (!Api.addonThere("film-editor")) return;
        Steps.Made made = Steps.feReel(ctx, "rv19", 2);
        String edit = "/api/film-editor/reel/" + made.r().str("id");
        try {
            JsonValue d = Api.get(edit);
            ok(edit, JsonValue.obj("doc", d.get("doc")));
            Api.importAndWait(made.r(), 0, Media.makeVideo(ctx.tmp().resolve("rv19.mp4"), 540, 960, 1, false, 30));   // scene 1 is now another length
            Http.Res e = Http.call("POST", edit + "/export", JsonValue.obj());
            eq(e.status(), 409, e);
            check(e.error().contains("changed"), e);
            Api.get(edit);   // reopened: it follows the scene
            ok(edit + "/export", JsonValue.obj());
        } finally {
            Steps.drop(made.r(), made.p());
        }
    }
    /**
     * Code review 2026-12-08 #49: a still is taken only of the editor's own stills (a path anywhere else is refused),
     * and an export that leaves out a piece whose file is gone says so.
     */
    static void filmStills(TestContext ctx) {
        if (!Api.addonThere("film-editor")) return;
        Path tmp = ctx.tmp();
        Steps.Made made = Steps.feReel(ctx, "rv49", 1);
        String rid = made.r().str("id"), edit = "/api/film-editor/reel/" + rid;
        try {
            Path outside = Steps.png(tmp.resolve("rv49-outside.png"), "green", "64x64");
            for (String bad : List.of(outside.toString(), "../../../../rv49-outside.png", "fr-zzzz.png")) {
                Http.Res d = Http.call("POST", "/api/film-editor/frame", JsonValue.obj("reel", rid, "src", JsonValue.obj("frame", bad), "t", 0));
                eq(d.status(), 404, bad, d);
            }
            JsonValue m = Steps.upload("/api/film-editor/media?reel=" + rid, Steps.png(tmp.resolve("rv49.png"), "red", "400x400"), "rv49.png");
            JsonValue media = m.get("media");
            JsonValue doc = Api.get(edit).get("doc");
            Steps.addMedia(doc, media);
            JsonValue item = JsonValue.obj("id", "it-rv49", "track", Steps.emptyTrack(doc), "src", JsonValue.obj("media", media.str("id")), "name", "RV49 gone", "at", 0.0, "in", 0.0,
                    "len", 1.0, "speed", 1, "volume", 0, "fade_in", 0, "fade_out", 0);
            doc.put("items", doc.get("items").copy().add(item));
            ok(edit, JsonValue.obj("doc", doc));
            JsonValue e = ok(edit + "/export", JsonValue.obj());
            check(!e.has("warning"), e.opt("warning"));
            List<Path> gone = Steps.rglob(ctx.data, media.str("file"));
            eq(gone.size(), 1, gone);
            Steps.unlink(gone.get(0));
            e = ok(edit + "/export", JsonValue.obj());
            check(e.has("warning") && e.str("warning").contains("RV49 gone") && e.str("warning").contains("1 piece"), e.opt("warning"));
        } finally {
            Steps.drop(made.r(), made.p());
        }
    }
}
