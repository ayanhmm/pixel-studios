package pixelstudios.web.catalog;

import testsupport.helpers.Ctx;
import testsupport.helpers.Http;
import testsupport.helpers.J;
import testsupport.helpers.Proc;
import testsupport.helpers.standins.FakeCommons;

import java.util.List;

import static testsupport.helpers.Api.newReel;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: generate (cards got from a prompt). */
final class GenerateTests {
    private GenerateTests() {}

    /**
     * Cards got from a prompt (card.gen): a picture card (a video's or project's character, place or thing) or a video
     * card; a search's results tried in order, scored by a scorer on this Mac (kept only at or above the threshold), the
     * background removed for a thing, the last one kept or a stop when none passes; kept in the Catalog (description =
     * prompt, tagged auto generated, its source not a tag) and linked to the card; a video's gen_due lists what to make.
     */
    static void generate(Ctx ctx) {
        J base = StandInModels.base(ctx, "stand-in-gen");
        J sc = ok("/api/local-models", base.with("name", "Gen scorer", "role", "score", "port", Proc.freePort()));   // always 0.73
        J vsc = ok("/api/local-models", base.with("name", "Gen video scorer", "role", "score", "port", Proc.freePort(), "media", J.arr("video")));
        J cut = ok("/api/local-models", base.with("name", "Gen remover", "role", "cutout", "port", Proc.freePort()));
        J gens = state().get("generators");
        check(gens.strs("id").containsAll(List.of("wikimedia-commons", "openverse-images", "lottiefiles", "wikimedia-commons-videos"))
                && gens.byId("wikimedia-commons-videos").str("medium").equals("video"), gens);
        J p = ok("/api/projects", J.obj("name", "Gen project", "topic", "t", "site", "kling", "format", "vertical"));
        J r = newReel(p.str("id"), "Gen video", List.of("a", "b"));
        String rid = r.str("id"), imgs = "/api/reels/" + rid + "/images";
        J place = ok(imgs, J.obj("kind", "place", "name", "The moon", "notes", ""));   // a card with no picture yet
        for (J bad : J.arr(J.obj("prompt", "", "via", "wikimedia-commons"), J.obj("prompt", "moon", "via", "kling"), J.obj("prompt", "moon", "via", "wikimedia-commons-videos"),
                J.obj("prompt", "moon", "via", "lottiefiles"), J.obj("prompt", "moon", "via", "wikimedia-commons", "tries", 9),
                J.obj("prompt", "moon", "via", "wikimedia-commons", "score", J.obj("via", cut.str("id"), "threshold", 1)),
                J.obj("prompt", "moon", "via", "wikimedia-commons", "cutout", J.obj("via", cut.str("id")))))
            check(Calls.post(imgs, J.obj("id", place.str("id"), "gen", bad)) == 400, bad);
        // a scene names the card before it has its picture
        String cid = r.get("clips").get(0).str("id"), clip = "/api/reels/" + rid + "/clips/" + cid;
        eq(ok(clip, J.obj("images", J.obj("place", place.str("id")))).get("images").get("place"), place.str("id"));
        check(Calls.post(clip, J.obj("images", J.obj("place", "s-nope"))) == 400);
        // none passes and it must: a stop
        J g = J.obj("prompt", "moon", "via", "wikimedia-commons", "tries", 2, "on_fail", "fail", "score", J.obj("via", sc.str("id"), "threshold", 0.9));
        J x = ok(imgs, J.obj("id", place.str("id"), "gen", g));
        check(x.get("gen_due").isTrue() && x.get("gen").num("tries") == 2, x);
        eq(reel(rid).get("gen_due").strs("id"), List.of(place.str("id")));
        Http.Res no = Http.call("POST", imgs + "/" + place.str("id") + "/generate");
        check(no.status() == 422 && no.error().contains("No try passed"), no);
        // none passes, keep the last
        g.put("on_fail", "last");
        ok(imgs, J.obj("id", place.str("id"), "gen", g));
        J d = ok(imgs + "/" + place.str("id") + "/generate");
        check(d.get("passed").isFalse() && d.get("attempts").size() == 2 && d.get("attempts").all(a -> a.get("score").is(0.73) && !a.truthy("ok")), d);
        // it passes: the first result is kept, the card gets its picture
        g.get("score").put("threshold", 0.5);
        ok(imgs, J.obj("id", place.str("id"), "gen", g));
        d = ok(imgs + "/" + place.str("id") + "/generate");
        check(d.get("passed").isTrue() && d.get("attempts").size() == 1, d);
        J im = Calls.image(d.str("id"));
        check(im.str("description").equals("moon") && im.get("tags").contains("auto generated") && im.get("tags").contains("place") && im.get("aliases").contains("moon")
                && im.str("source").equals("commons") && !im.get("tags").contains("wikimedia commons"), im);
        J card = reel(rid).get("images").byId(place.str("id"));
        check(card.get("library").is(d.str("id")) && card.truthy("image") && card.get("gen").get("result").get("id").is(d.str("id")), card);
        eq(reel(rid).get("gen_due"), J.arr());
        g.put("prompt", "full moon");
        ok(imgs, J.obj("id", place.str("id"), "gen", g));
        eq(reel(rid).get("gen_due").strs("id"), List.of(place.str("id")));   // changed: made again at the next Compile
        // each source's own options (as its search pop-up has them), checked, kept and used: Commons' kind of file
        J commons = gens.byId("wikimedia-commons");
        check(commons.truthy("options") && commons.get("options").any(o -> o.str("key").equals("type")), commons);
        for (J bad : J.arr(J.obj("type", "gif"), J.obj("nope", 1), J.obj("minw", "wide"), J.obj("transparent", "yes")))
            check(Calls.post(imgs, J.obj("kind", "thing", "name", "Bad", "gen", J.obj("prompt", "x", "via", "wikimedia-commons", "options", bad))) == 400, bad);
        J rk = ok(imgs, J.obj("kind", "thing", "name", "Rocket", "gen", J.obj("prompt", "rocket", "via", "wikimedia-commons", "options", J.obj("type", "png", "minw", "100", "transparent", false))));
        check(rk.get("gen").get("options").str("type").equals("png"), rk);
        FakeCommons.BUSY = 1;   // Commons says "too many searches" once: the studio waits and asks again, and the card is made
        d = ok(imgs + "/" + rk.str("id") + "/generate");
        check(FakeCommons.BUSY == 0);
        check(Calls.image(d.str("id")).str("file").endsWith(".png"), d);   // only PNGs were searched
        // generated only when the card has none: a picture picked by hand is kept, never made again (even after a change)
        J hand = ok(imgs, J.obj("kind", "thing", "name", "Hand-picked"));
        ok(imgs + "/" + hand.str("id") + "/image?from_image=" + d.str("id"));
        hand = ok(imgs, J.obj("id", hand.str("id"), "gen", J.obj("prompt", "something else", "via", "wikimedia-commons")));
        check(hand.truthy("image") && hand.get("gen_due").isFalse() && !reel(rid).get("gen_due").strs("id").contains(hand.str("id")), hand);
        // a project's thing: its background removed first (a photo), the cut-out linked; due for a video only once a scene names it
        String pimgs = "/api/projects/" + p.str("id") + "/images";
        J th = ok(pimgs, J.obj("kind", "thing", "name", "Planet", "notes", "", "gen", J.obj("prompt", "planet", "via", "openverse-images", "cutout", J.obj("via", cut.str("id")))));
        check(!reel(rid).get("gen_due").strs("id").contains(th.str("id")));
        ok(clip, J.obj("images", J.obj("place", place.str("id"), "things", J.arr(th.str("id")))));
        J due = reel(rid).get("gen_due");
        check(due.byId(th.str("id")).str("owner").equals("project") && due.byId(th.str("id")).str("list").equals("images"), due);
        d = ok(pimgs + "/" + th.str("id") + "/generate");
        J cutimg = Calls.image(d.str("id"));   // (2026-12-03) the found picture, with its variant without a background
        J pcard = Calls.projectOf(p.str("id")).get("images").byId(th.str("id"));
        J cv = cutimg.get("variants").byId(pcard.str("variant"));
        check(pcard.get("library").is(d.str("id")) && cv.get("transparent").isTrue() && cv.truthy("cutout_by") && cv.str("source").startsWith("background removal"), pcard, cutimg);
        videoCard(rid, cid, vsc);
        hostileFiles(imgs);
        check(Calls.post(imgs + "/s-nope/generate", null) == 404);
        StandInModels.stopAndRemove(sc, vsc, cut);
    }

    /**
     * (review 2026-12-11, 2026-12-15) A result's file is fetched only from the API's own server or over https from a public
     * address, and a redirect is checked the same way: here the files are said to be on "localhost" (not the API's own
     * 127.0.0.1) or sent there by a redirect, so none is fetched, each is one failed try, and the answer says why.
     */
    private static void hostileFiles(String imgs) {
        J card = ok(imgs, J.obj("kind", "thing", "name", "Far away", "gen", J.obj("prompt", "moon", "via", "wikimedia-commons", "tries", 2, "on_fail", "fail")));
        String url = imgs + "/" + card.str("id") + "/generate";
        try {
            FakeCommons.FILE_HOST = "localhost";
            FakeCommons.SEEN.clear();
            Http.Res r = Http.call("POST", url);
            check(r.status() == 422 && r.error().contains("2 tried") && r.error().contains("secure (https)"), r);
            check(FakeCommons.SEEN.stream().noneMatch(a -> a.startsWith("/files/")), FakeCommons.SEEN);
            FakeCommons.FILE_HOST = null;
            FakeCommons.REDIRECT = true;
            FakeCommons.SEEN.clear();
            r = Http.call("POST", url);
            check(r.status() == 422 && r.error().contains("secure (https)"), r);
            check(FakeCommons.SEEN.stream().anyMatch(a -> a.startsWith("/files/hop-")) && FakeCommons.SEEN.stream().noneMatch(a -> a.startsWith("/files/behind-")), FakeCommons.SEEN);
        } finally {
            FakeCommons.FILE_HOST = null;
            FakeCommons.REDIRECT = false;
        }
        J ok = ok(url);   // and the stand-in's own files are still fetched
        check(ok.get("passed").isTrue(), ok);
    }

    /** A video card, kept small and short; a scene's background names the card. */
    private static void videoCard(String rid, String cid, J vsc) {
        String videos = "/api/reels/" + rid + "/videos";
        J vc = ok(videos, J.obj("name", "Clouds", "gen", J.obj("prompt", "clouds", "via", "wikimedia-commons-videos", "score", J.obj("via", vsc.str("id"), "threshold", 0.5))));
        check(vc.str("id").startsWith("v-") && vc.str("video").equals("") && vc.get("gen_due").isTrue(), vc);
        check(Calls.post(videos, J.obj("name", "Bad", "gen", J.obj("prompt", "x", "via", "wikimedia-commons"))) == 400);   // a picture search for a video
        eq(ok("/api/reels/" + rid + "/clips/" + cid, J.obj("bg", J.obj("video", vc.str("id")))).get("bg"), J.obj("video", vc.str("id")));
        J d = ok(videos + "/" + vc.str("id") + "/generate");
        J v = state().get("videos").byId(d.str("id"));
        check(v.str("quality").equals("480") && v.dbl("duration") <= 30.5 && v.get("tags").contains("auto generated") && v.str("source").equals("commons"), v);
        eq(reel(rid).get("videos").byId(vc.str("id")).get("video"), d.str("id"));
        testsupport.helpers.Api.delete(videos + "/" + vc.str("id"));
        check(!reel(rid).get("videos").strs("id").contains(vc.str("id")));
    }
}
