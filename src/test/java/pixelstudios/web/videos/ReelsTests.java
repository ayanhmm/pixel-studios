package pixelstudios.web.videos;

import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.Http;
import testsupport.helpers.J;
import testsupport.helpers.Media;
import testsupport.helpers.Text;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: reels. */
final class ReelsTests {
    private ReelsTests() {}

    static void reels(Ctx ctx) throws IOException {
        // script only
        J r = Api.newReel("cinematic-nature", "Leopard <dawn>", List.of("stalking on a ridge", "close-up"), J.obj("script", "Hook: they can't roar.", "stage", "script"));
        check(r.get("phase").is("script") && r.get("stage").is("script") && r.get("script").is("Hook: they can't roar."), r);
        String rid = r.str("id"), base = "/api/reels/" + rid;
        Path folder = ctx.data.resolve("work/reels/" + r.str("folder"));
        check(Text.read(folder.resolve("script.md")).equals("Hook: they can't roar.") && Files.exists(folder.resolve("reel.json")));
        String full = r.get("clips").get(0).str("full_prompt");
        check(full.startsWith("Cinematic documentary shot") && full.contains(", stalking on a ridge, photorealistic"), full);
        eq(Vid.post(base, J.obj("stage", "later")), 400);
        r = ok(base, J.obj("stage", "making", "script", "Hook v2"));
        check(r.get("phase").is("in progress") && Text.read(folder.resolve("script.md")).equals("Hook v2"), r.get("phase"));
        try (Stream<Path> s = Files.walk(ctx.data.resolve("versions"))) {
            check(s.anyMatch(x -> x.getParent() != null && x.getParent().getFileName().toString().equals("script.md")), "no kept version of script.md");
        }
        // clips: edit, import (copy), upload, order, delete
        J c0 = r.get("clips").get(0);
        J c = ok(base + "/clips/" + c0.str("id"), J.obj("prompt", "leaping"));
        check(c.get("prompt").is("leaping") && c.str("full_prompt").contains(", leaping,"), c);
        Api.importAndWait(r, 0, ctx.wide);
        check(Files.exists(ctx.wide), "import must copy, not move");
        J c1 = r.get("clips").get(1);
        Http.Res d = Vid.send(base + "/clips/" + c1.str("id") + "/upload", ctx.tall, "my%20clip.mp4");
        check(d.status() == 200 && d.json().get("source_manual").isTrue(), d);
        Api.waitFor(() -> Vid.clip(rid, 1).get("status").is("ready"), "uploaded clip");
        J rr = reel(rid);
        for (J cl : rr.get("clips")) {   // kept only as downloaded: no cropped copy; the crop is applied at Build
            check(cl.str("original").startsWith("downloads/kling/" + r.str("folder") + "/") && cl.get("file").is("user-data/" + cl.str("original")), cl);
            check(!cl.has("cropped") && cl.get("width").dbl() > 0 && cl.get("height").dbl() > 0 && cl.get("duration").dbl() > 0, cl);
        }
        check(!Files.exists(folder.resolve("cropped")));
        eq(Vid.send(base + "/clips/" + c1.str("id") + "/upload", new byte[] {'x'}, "notes.txt").status(), 400);
        eq(Vid.post(base + "/clips/" + c1.str("id") + "/import", J.obj("path", "/etc/passwd")), 400);
        // build
        J b = Api.built(r);
        check(b.get("phase").is("ready") && b.get("final_format").is("vertical") && 5.5 < b.dbl("final_duration") && b.dbl("final_duration") < 6.6, b.get("final_duration"));
        Media.checkSpec(ctx.data.resolve(b.str("final")), 1080, 1920);
        Http.Res vid = Http.call("GET", "/" + b.str("final_file"), null, Map.of("Range", "bytes=0-99"));
        check(vid.status() == 206 && vid.bytes().length == 100, vid.status(), vid.bytes().length);
        // reorder makes the build stale; bad order refused
        List<String> ids = b.get("clips").strs("id");
        List<String> back = ids.reversed();
        eq(Vid.post(base + "/order", J.obj("clip_ids", ids.subList(0, 1))), 400);
        J o = ok(base + "/order", J.obj("clip_ids", back));
        check(o.get("clips").strs("id").equals(back) && o.get("final_stale").isTrue() && o.get("phase").is("in progress"), o);
        check(o.get("publish").get("instagram").values().stream().allMatch(x -> x.get("state").is("not ready")), o.get("publish"));
        Api.built(r);
        // add / delete clip
        J nc = ok(base + "/clips", J.obj("prompt", "extra"));
        eq(reel(rid).get("clips").size(), 3);
        Api.delete(base + "/clips/" + nc.str("id"));
        check(reel(rid).get("clips").size() == 2 && reel(rid).get("final_stale").isTrue());
        Api.built(r);
        J rj = Text.json(folder.resolve("reel.json"));
        check(rj.get("clip_order").is(back) && !rj.has("publish") && !rj.has("clips"), rj);
        ctx.kept.put("vertical_reel", rid);
        landscape(ctx);
        // deleting a reel removes its folder and its downloads
        J gone = Api.newReel("anime-shorts", "Temp");
        Api.importAndWait(gone, 0, ctx.tall);
        Path dl = ctx.data.resolve("downloads/seedance-dreamina/" + gone.str("folder"));
        check(Files.exists(dl));
        Api.delete("/api/reels/" + gone.str("id"));
        check(!Files.exists(ctx.data.resolve("work/reels/" + gone.str("folder"))) && !Files.exists(dl) && !Files.exists(dl.getParent()));
    }

    /** Landscape: changing the project's shape is for its new videos; one already made keeps its shape (and isn't stale). */
    private static void landscape(Ctx ctx) {
        J p = ok("/api/projects", J.obj("name", "Wide", "site", "pixverse"));
        J old = Api.newReel(p.str("id"), "Wide one");
        Api.importAndWait(old, 0, ctx.tall);
        Api.built(old);
        J pp = ok("/api/projects", J.obj("id", p.get("id"), "format", "landscape", "prompt_suffix", "wide shot"));
        check(pp.get("videos_kept").is(1) && pp.get("recropping").isFalse(), pp);
        J ro = reel(old.str("id"));
        check(ro.get("format").is("vertical") && ro.get("final_stale").isFalse() && ro.get("frozen").get("format").is(J.obj("v", "vertical")), ro);
        check(!ro.get("clips").get(0).str("full_prompt").contains("wide shot"));   // its prompts keep the style words it had
        eq(Api.built(old).get("final_format"), "vertical");
        J w = Api.newReel(p.str("id"), "Wide two");   // a new video gets the new shape
        String wid = w.str("id");
        check(reel(wid).get("format").is("landscape") && !reel(wid).has("frozen") && Vid.clip(wid, 0).str("full_prompt").contains("wide shot"), reel(wid));
        Api.importAndWait(w, 0, ctx.tall);
        // a clip's own crop wins over the project's, and makes the build stale
        String clip = "/api/reels/" + wid + "/clips/" + Vid.clip(wid, 0).str("id");
        eq(Vid.post(clip, J.obj("crop", J.obj("top", 95))), 400);
        eq(ok(clip, J.obj("crop", J.obj("top", 10, "bottom", 10, "left", 0, "right", 0))).get("crop").get("top"), 10);
        check(!ok(clip, J.obj("crop", null)).has("crop"));
        J wb = Api.built(w);
        check(wb.get("final_format").is("landscape") && wb.get("format").is("landscape"), wb);
        Media.checkSpec(ctx.data.resolve(wb.str("final")), 1920, 1080);
        eq(wb.get("youtube_kind"), "video");
        for (J x : wb.get("publish").get("instagram").values())
            check(x.get("state").is("not suitable") && x.str("why_not").contains("Landscape"), x);
        ctx.kept.put("landscape_reel", wid);
    }
}
