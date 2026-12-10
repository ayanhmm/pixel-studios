package areas.review_fixes;

import helpers.Api;
import helpers.Ctx;
import helpers.Http;
import helpers.J;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static areas.review_fixes.Shared.post;
import static helpers.Api.ok;
import static helpers.Api.reel;
import static helpers.Api.state;
import static helpers.Check.check;
import static helpers.Check.eq;

/** Test groups: rv10, rv11, rv12. */
final class Rv10Tests {
    private Rv10Tests() {}

    /** Refused because the video uses it. */
    private static void inUse(String path) {
        Http.Res d = Http.call("DELETE", path);
        check(d.status() == 400 && d.error().contains("TEST rv10 v"), d);
    }

    /**
     * Code review 2026-12-08 #10: a Catalog sound or picture (or a variant) that something uses can't be deleted; the
     * answer says where it's used. Once nothing uses it, it can.
     */
    static void rv10(Ctx ctx) {
        Path wav = Shared.sine(ctx.tmp().resolve("rv10.wav"), "sine=f=440:duration=0.5");
        J a = Shared.upload("/api/audio/upload?kind=effect&name=TEST%20rv10%20ding", wav, "rv10.wav");
        String aid = Shared.under(a, "audio").str("id");
        String sq = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"#3c9\"/></svg>";
        J im = ok("/api/images/code", J.obj("name", "TEST rv10 pic", "svg", sq, "tags", "thing"));
        String iid = im.str("id");
        J var = ok("/api/images/" + iid + "/variants", J.obj("name", "Other", "svg", sq.replace("#3c9", "#93c")));
        String vid = var.get("variants").find(v -> v.str("name").equals("Other")).str("id");
        J p = Shared.project("TEST rv10");
        J r = Api.newReel(p.str("id"), "TEST rv10 v");
        String rid = r.str("id");
        try {
            ok("/api/reels/" + rid, J.obj("audios", J.arr(aid)));
            inUse("/api/audio/" + aid);
            J card = ok("/api/reels/" + rid + "/images", J.obj("kind", "thing", "name", "rv10 thing"));
            ok("/api/reels/" + rid + "/images/" + card.str("id") + "/image?from_image=" + iid, J.obj());
            inUse("/api/images/" + iid);
            ok("/api/reels/" + rid + "/images/" + card.str("id") + "/image?from_image=" + iid + "&variant=" + vid, J.obj());   // the card shows that variant
            inUse("/api/images/" + iid + "/variants/" + vid);
        } finally {
            Shared.drop(r, p);
        }
        Api.delete("/api/audio/" + aid);   // nothing uses them now
        Api.delete("/api/images/" + iid + "/variants/" + vid);
        Api.delete("/api/images/" + iid);
    }

    /** What a slow call gave: the picture, the answer, and the stand-in model. */
    private record Raced(J im, Http.Res answer, J model) {}

    /** Start a slow call to a stand-in (it waits while models/<folder>/slow exists), delete the picture meanwhile. */
    private static Raced slowRace(Ctx ctx, String role, String path) {
        Shared.Model stand = Shared.standIn(ctx, "rv11-" + role, role);
        Path pic = Shared.png(ctx.tmp().resolve("rv11.png"), "green", "200x200");
        J im = Shared.under(Shared.upload("/api/images/upload?name=TEST%20rv11", pic, "rv11.png"), "image");
        String iid = im.str("id");
        Path slow = helpers.Text.write(stand.folder().resolve("slow"), "x");
        var call = new Shared.Background<>(() -> Http.send(helpers.Env.B + path.replace("{id}", iid), "POST",
                J.obj("via", stand.m().str("id")).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8),
                Map.of("Content-Type", "application/json"), 60));
        Api.sleep(2.5);
        Api.delete("/api/images/" + iid);
        call.join(60);
        Shared.unlink(slow);
        return new Raced(im, call.result(), stand.m());
    }

    /**
     * Code review 2026-12-08 #11: a picture deleted while its background is being removed, or while it's scored, isn't
     * written back (409), and stays deleted.
     */
    static void rv11(Ctx ctx) {
        String[][] runs = {{"cutout", "/api/images/{id}/cutout"}, {"score", "/api/images/{id}/score"}};
        for (String[] run : runs) {
            String role = run[0];
            Raced got = slowRace(ctx, role, run[1]);
            String iid = got.im().str("id");
            eq(got.answer().status(), 409, role, got.answer());
            check(!Shared.ids(state().get("images")).contains(iid), role);
            check(!Files.exists(ctx.data.resolve("media").resolve("images").resolve(iid + ".json")), role);
            J it = Shared.binItem(x -> x.get("meta").opt("id").is(iid));
            if (it.truthy()) {
                Shared.restore(it.str("id"));
                Api.delete("/api/images/" + iid);
            }
            Api.delete("/api/local-models/" + got.model().str("id"));
        }
    }

    /**
     * Code review 2026-12-08 #12: a refused video edit changes nothing (it used to change what passed its check and
     * save it with the next edit); a left-menu layout naming an unknown project moves nothing.
     */
    static void rv12(Ctx ctx) {
        J p = Shared.project("TEST rv12");
        J r = Api.newReel(p.str("id"), "TEST rv12 v");
        String rid = r.str("id");
        try {
            J before = reel(rid).opt("voice_volume");
            eq(post("/api/reels/" + rid, J.obj("voice_volume", 150, "captions", "auto")), 400);
            eq(post("/api/reels/" + rid, J.obj("voice_volume", 150, "posted", J.obj("where", "x".repeat(61)))), 400);
            ok("/api/reels/" + rid, J.obj("title", "TEST rv12 v2"));
            eq(reel(rid).opt("voice_volume"), before, reel(rid).opt("voice_volume"));
            eq(post("/api/projects/layout", J.obj("folders", J.arr(), "items", J.arr(J.obj("id", p.str("id"), "folder", "TEST rv12 folder"), J.obj("id", "nope", "folder", "")))), 400);
            J now = Shared.projectNow(p.str("id"));
            eq(now.has("folder") ? now.get("folder") : J.of(""), "");
        } finally {
            Shared.drop(r, p);
        }
    }
}
