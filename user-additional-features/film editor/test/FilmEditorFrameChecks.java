package addontests.filmeditor;

import pixelstudios.web.addons.AudioChecks;
import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.Http;
import testsupport.helpers.J;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Check.check;

/** Part of the film_editor_review group: a picture on the frame, saved versions, a voice piece's words. */
final class FilmEditorFrameChecks {
    private FilmEditorFrameChecks() {}

    private static boolean isRed(int[] c) { return c[0] > 200 && c[1] < 60 && c[2] < 60; }   // (the test video is magenta and green)

    static void onTheFrame(Ctx ctx, String rid, String c0, String piece) {
        String editor = "/api/film-editor/reel/" + rid;
        // place, size, crop and shape: checked, then drawn in the export as the page draws it
        J doc = Api.get(editor).get("doc");
        Path pic = AudioChecks.redPicture(ctx.tmp().resolve("fe-red.png"));
        J im = Api.okRaw("/api/images/upload?name=FE%20red", pic);
        String imid = (im.truthy("image") ? im.get("image") : im).str("id");
        for (J x : doc.get("items"))
            if (x.get("src").truthy("scene")) x.put("mute", true);
        J red = J.obj("id", "it-red1", "track", "v2", "src", J.obj("image", imid), "name", "Red", "at", 0.2, "in", 0, "len", 2.0, "speed", 1, "volume", 100, "fade_in", 0, "fade_out", 0, "fit", "fill",
                "box", J.obj("x", 0.5, "y", 0.5, "w", 0.4, "h", 0.4 * 1080 / 1920), "shape", "circle");
        for (J bad : List.of(J.obj("box", J.obj("x", 0, "y", 0, "w", 0, "h", 1)), J.obj("crop", J.obj("l", 0.6, "r", 0.6)), J.obj("shape", "blob"), J.obj("round", 2))) {
            J wrong = red.copy();
            for (String k : bad.keys()) wrong.put(k, bad.get(k));
            J b = doc.copy();
            b.get("items").add(wrong);
            Http.Res e = Support.post(editor, J.obj("doc", b));
            check(e.status() == 400, bad, e);
        }
        J b = doc.copy();
        b.get("items").add(red.with("track", "a1", "src", J.obj("audio", piece)));
        Http.Res e = Support.post(editor, J.obj("doc", b));
        check(e.status() == 400 && e.error().contains("video track"), e);
        doc.get("items").add(red);
        doc.put("end_fade", 0);
        ok(editor, J.obj("doc", doc));
        J finalBefore = reel(rid).opt("final");
        // 💾 saved versions: kept, newest first, the Final video unchanged
        J s1 = ok(editor + "/save", J.obj("name", "Cut A")).get("save");
        J s2 = ok(editor + "/save", J.obj("name", "")).get("save");
        J rr = reel(rid);
        List<String> both = List.of(s2.str("id"), s1.str("id"));
        check(rr.get("post_saves").strs("id").equals(both) && s1.str("name").equals("Cut A") && s2.str("name").equals("Version 2"), rr.get("post_saves"));
        check(rr.opt("final").is(finalBefore) && !rr.opt("post").opt("file").truthy(), rr.opt("post"));
        Path out = ctx.data.resolve(s1.str("file"));
        check(Files.isRegularFile(out) && Math.abs(s1.dbl("duration") - rr.get("post_saves").get(0).dbl("duration")) < 0.05);
        double cx = 0.7, cy = 0.5 + 0.2 * 1080 / 1920;   // the circle's middle (its box: x 0.5–0.9)
        int[] mid = AudioChecks.pixel(out, 1.0, cx, cy), corner = AudioChecks.pixel(out, 1.0, 0.505, 0.505), outOf = AudioChecks.pixel(out, 1.0, 0.3, 0.3);
        check(isRed(mid), Arrays.toString(mid));   // red inside the circle
        check(!isRed(corner), Arrays.toString(corner));   // its box's corner is outside the circle
        check(!isRed(outOf), Arrays.toString(outOf));   // outside its box
        int[] later = AudioChecks.pixel(out, 2.6, cx, cy);
        check(!isRed(later), Arrays.toString(later));   // after it ends
        // deleted into Recently deleted, and back
        Api.delete(editor + "/saves/" + s1.str("id"));
        check(reel(rid).get("post_saves").strs("id").equals(List.of(s2.str("id"))) && !Files.exists(out));
        J item = Api.get("/api/bin").get("items").find(x -> x.str("kind").equals("post-save") && x.get("meta").opt("reel").is(rid));
        ok("/api/bin/restore", J.obj("ids", J.arr(item.str("id"))));
        check(reel(rid).get("post_saves").strs("id").equals(both) && Files.isRegularFile(out));
        // a voice piece's words spoken: needs its words
        String speak = "/api/reels/" + rid + "/clips/" + c0 + "/voice-more/speak";
        e = Support.post(speak, J.obj("text", ""));
        check(e.status() == 400 && e.error().contains("Write"), e);
        e = Support.post(speak, J.obj("text", "hi", "pick", "nope"));
        check(e.status() == 400, e);
    }
}
