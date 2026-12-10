package areas.review_fixes;

import helpers.Api;
import helpers.Ctx;
import helpers.Http;
import helpers.J;
import helpers.Media;
import helpers.Proc;

import java.nio.file.Path;
import java.util.Arrays;

import static helpers.Api.ok;
import static helpers.Api.reel;
import static helpers.Check.check;
import static helpers.Check.eq;

/** Test groups: rv15, rv17, rv18, rv19 (the film editor). */
final class Rv15Tests {
    private Rv15Tests() {}

    /**
     * Code review 2026-12-08 #15: ❄ Freeze frame works on a file brought into a studio video (it read an empty edit,
     * so it always said the file wasn't there).
     */
    static void rv15(Ctx ctx) {
        if (!Api.addonThere("film-editor")) return;
        Shared.Made made = Shared.feReel(ctx, "rv15", 1);
        String rid = made.r().str("id");
        try {
            Path video = Media.makeVideo(ctx.tmp().resolve("rv15.mp4"), 320, 240, 2, true, 30);
            J media = Shared.upload("/api/film-editor/media?reel=" + rid, video, "rv15.mp4").get("media");
            J doc = Api.get("/api/film-editor/reel/" + rid).get("doc");
            addMedia(doc, media);
            ok("/api/film-editor/reel/" + rid, J.obj("doc", doc));
            J fr = ok("/api/film-editor/frame", J.obj("reel", rid, "src", J.obj("media", media.str("id")), "t", 0.5));
            check(fr.str("frame").startsWith("fr-") && fr.truthy("url"), fr);
        } finally {
            Shared.drop(made.r(), made.p());
        }
    }

    /** One more file in the edit. */
    static void addMedia(J doc, J media) {
        J all = doc.truthy("media") ? doc.get("media") : J.arr();
        doc.put("media", all.copy().add(media));
    }

    /** The first video track with nothing on it. */
    static String emptyTrack(J doc) {
        return doc.get("tracks").find(t -> t.str("kind").equals("video") && !doc.get("items").any(x -> x.str("track").equals(t.str("id")))).str("id");
    }

    /** The colour (red, green, blue) of one point of the frame at this time. */
    private static int[] pixel(Path video, double t, double fx, double fy) {
        int w = 1080, h = 1920;
        byte[] raw = Proc.run("ffmpeg", "-v", "error", "-ss", t, "-i", video, "-frames:v", "1", "-f", "rawvideo", "-pix_fmt", "rgb24", "-").stdoutBytes();
        int i = ((int) (fy * h) * w + (int) (fx * w)) * 3;
        check(raw.length >= i + 3, "no frame", video, raw.length);
        return new int[] {raw[i] & 255, raw[i + 1] & 255, raw[i + 2] & 255};
    }

    /** Put a file on an empty track with these settings, export, and give the exported file. */
    private static Path place(Ctx ctx, J r, J media, J item) {
        String edit = "/api/film-editor/reel/" + r.str("id");
        J doc = Api.get(edit).get("doc");
        addMedia(doc, media);
        J it = J.obj("id", "it-rvtest", "track", emptyTrack(doc), "src", J.obj("media", media.str("id")), "name", "rv", "at", 0.0, "in", 0.0, "len", 1.5, "speed", 1, "volume", 0,
                "fade_in", 0, "fade_out", 0);
        for (String k : item.keys()) it.put(k, item.get(k));
        doc.put("items", doc.get("items").copy().add(it));
        ok(edit, J.obj("doc", doc));
        J e = ok(edit + "/export", J.obj());
        return ctx.data.resolve(e.has("file") ? e.str("file") : reel(r.str("id")).get("post").str("file"));
    }

    /** Code review 2026-12-08 #17: Corners at 0 % are square in the export, as in the preview (it was 12 % rounded). */
    static void rv17(Ctx ctx) {
        if (!Api.addonThere("film-editor")) return;
        Shared.Made made = Shared.feReel(ctx, "rv17", 1);
        try {
            Path pic = Shared.png(ctx.tmp().resolve("rv17.png"), "red", "400x400");
            J m = Shared.upload("/api/film-editor/media?reel=" + made.r().str("id"), pic, "rv17.png");
            Path out = place(ctx, made.r(), m.get("media"), J.obj("box", J.obj("x", 0.2, "y", 0.2, "w", 0.6, "h", 0.6), "shape", "rounded", "round", 0, "fit", "fill"));
            int[] px = pixel(out, 0.5, 0.203, 0.2015);   // just inside the box's top-left corner: red when square
            check(px[0] > 180 && px[1] < 80 && px[2] < 80, Arrays.toString(px));
        } finally {
            Shared.drop(made.r(), made.p());
        }
    }

    /**
     * Code review 2026-12-08 #18: a phone video stored on its side with a rotation tag is cropped as it's shown (ffmpeg
     * turns its frames): here its right half (blue, as shown) is cut off, so only red is left.
     */
    static void rv18(Ctx ctx) {
        if (!Api.addonThere("film-editor")) return;
        Shared.Made made = Shared.feReel(ctx, "rv18", 1);
        try {
            Path tmp = ctx.tmp();
            Path shown = tmp.resolve("rv18-shown.mp4");   // portrait as shown: left half red, right half blue
            Proc.must("ffmpeg", "-y", "-v", "error", "-f", "lavfi", "-i", "color=c=red:s=180x320:d=2", "-f", "lavfi", "-i", "color=c=blue:s=180x320:d=2",
                    "-filter_complex", "[0][1]hstack,crop=180:320:90:0[v]", "-map", "[v]", "-pix_fmt", "yuv420p", shown);
            Path side = tmp.resolve("rv18-side.mp4");   // stored on its side, with a tag that turns it back
            Proc.must("ffmpeg", "-y", "-v", "error", "-i", shown, "-vf", "transpose=1", "-pix_fmt", "yuv420p", tmp.resolve("rv18-t.mp4"));
            Proc.must("ffmpeg", "-y", "-v", "error", "-display_rotation", "90", "-i", tmp.resolve("rv18-t.mp4"), "-c", "copy", side);
            byte[] chk = Proc.run("ffmpeg", "-v", "error", "-i", side, "-frames:v", "1", "-f", "rawvideo", "-pix_fmt", "rgb24", "-").stdoutBytes();
            check(chk.length == 180 * 320 * 3 && (chk[0] & 255) > 180 && (chk[(160 * 180 + 170) * 3 + 2] & 255) > 180, "the test file isn't shown as expected");
            J m = Shared.upload("/api/film-editor/media?reel=" + made.r().str("id"), side, "rv18.mp4");
            Path out = place(ctx, made.r(), m.get("media"), J.obj("box", J.obj("x", 0.25, "y", 0.25, "w", 0.5, "h", 0.5), "crop", J.obj("l", 0, "t", 0, "r", 0.5, "b", 0), "fit", "fill"));
            for (double fx : new double[] {0.3, 0.5, 0.7}) {
                int[] px = pixel(out, 0.5, fx, 0.5);
                check(px[0] > 150 && px[2] < 100, fx, Arrays.toString(px));
            }
        } finally {
            Shared.drop(made.r(), made.p());
        }
    }

    /**
     * Code review 2026-12-08 #19: a scene remade while the film editor is open: ⬇ Export says the video changed (it
     * used to export something other than the preview, silently).
     */
    static void rv19(Ctx ctx) {
        if (!Api.addonThere("film-editor")) return;
        Shared.Made made = Shared.feReel(ctx, "rv19", 2);
        String edit = "/api/film-editor/reel/" + made.r().str("id");
        try {
            J d = Api.get(edit);
            ok(edit, J.obj("doc", d.get("doc")));
            Api.importAndWait(made.r(), 0, Media.makeVideo(ctx.tmp().resolve("rv19.mp4"), 540, 960, 1, false, 30));   // scene 1 is now another length
            Http.Res e = Http.call("POST", edit + "/export", J.obj());
            eq(e.status(), 409, e);
            check(e.error().contains("changed"), e);
            Api.get(edit);   // reopened: it follows the scene
            ok(edit + "/export", J.obj());
        } finally {
            Shared.drop(made.r(), made.p());
        }
    }
}
