package pixelstudios.web.catalog;

import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;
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
    static void generate(TestContext ctx) {
        JsonValue base = StandInModels.base(ctx, "stand-in-gen");
        JsonValue sc = ok("/api/local-models", base.with("name", "Gen scorer", "role", "score", "port", Programs.freePort()));   // always 0.73
        JsonValue vsc = ok("/api/local-models", base.with("name", "Gen video scorer", "role", "score", "port", Programs.freePort(), "media", JsonValue.arr("video")));
        JsonValue cut = ok("/api/local-models", base.with("name", "Gen remover", "role", "cutout", "port", Programs.freePort()));
        JsonValue gens = state().get("generators");
        check(gens.strs("id").containsAll(List.of("wikimedia-commons", "openverse-images", "lottiefiles", "wikimedia-commons-videos"))
                && gens.byId("wikimedia-commons-videos").str("medium").equals("video"), gens);
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Gen project", "topic", "t", "site", "kling", "format", "vertical"));
        JsonValue r = newReel(p.str("id"), "Gen video", List.of("a", "b"));
        String rid = r.str("id"), imgs = "/api/reels/" + rid + "/images";
        JsonValue place = ok(imgs, JsonValue.obj("kind", "place", "name", "The moon", "notes", ""));   // a card with no picture yet
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("prompt", "", "via", "wikimedia-commons"), JsonValue.obj("prompt", "moon", "via", "kling"), JsonValue.obj("prompt", "moon", "via", "wikimedia-commons-videos"),
                JsonValue.obj("prompt", "moon", "via", "lottiefiles"), JsonValue.obj("prompt", "moon", "via", "wikimedia-commons", "tries", 9),
                JsonValue.obj("prompt", "moon", "via", "wikimedia-commons", "score", JsonValue.obj("via", cut.str("id"), "threshold", 1)),
                JsonValue.obj("prompt", "moon", "via", "wikimedia-commons", "cutout", JsonValue.obj("via", cut.str("id")))))
            check(Calls.post(imgs, JsonValue.obj("id", place.str("id"), "gen", bad)) == 400, bad);
        // a scene names the card before it has its picture
        String cid = r.get("clips").get(0).str("id"), clip = "/api/reels/" + rid + "/clips/" + cid;
        eq(ok(clip, JsonValue.obj("images", JsonValue.obj("place", place.str("id")))).get("images").get("place"), place.str("id"));
        check(Calls.post(clip, JsonValue.obj("images", JsonValue.obj("place", "s-nope"))) == 400);
        // none passes and it must: a stop
        JsonValue g = JsonValue.obj("prompt", "moon", "via", "wikimedia-commons", "tries", 2, "on_fail", "fail", "score", JsonValue.obj("via", sc.str("id"), "threshold", 0.9));
        JsonValue x = ok(imgs, JsonValue.obj("id", place.str("id"), "gen", g));
        check(x.get("gen_due").isTrue() && x.get("gen").num("tries") == 2, x);
        eq(reel(rid).get("gen_due").strs("id"), List.of(place.str("id")));
        Http.Res no = Http.call("POST", imgs + "/" + place.str("id") + "/generate");
        check(no.status() == 422 && no.error().contains("No try passed"), no);
        // none passes, keep the last
        g.put("on_fail", "last");
        ok(imgs, JsonValue.obj("id", place.str("id"), "gen", g));
        JsonValue d = ok(imgs + "/" + place.str("id") + "/generate");
        check(d.get("passed").isFalse() && d.get("attempts").size() == 2 && d.get("attempts").all(a -> a.get("score").is(0.73) && !a.truthy("ok")), d);
        // it passes: the first result is kept, the card gets its picture
        g.get("score").put("threshold", 0.5);
        ok(imgs, JsonValue.obj("id", place.str("id"), "gen", g));
        d = ok(imgs + "/" + place.str("id") + "/generate");
        check(d.get("passed").isTrue() && d.get("attempts").size() == 1, d);
        JsonValue im = Calls.image(d.str("id"));
        check(im.str("description").equals("moon") && im.get("tags").contains("auto generated") && im.get("tags").contains("place") && im.get("aliases").contains("moon")
                && im.str("source").equals("commons") && !im.get("tags").contains("wikimedia commons"), im);
        JsonValue card = reel(rid).get("images").byId(place.str("id"));
        check(card.get("library").is(d.str("id")) && card.truthy("image") && card.get("gen").get("result").get("id").is(d.str("id")), card);
        eq(reel(rid).get("gen_due"), JsonValue.arr());
        g.put("prompt", "full moon");
        ok(imgs, JsonValue.obj("id", place.str("id"), "gen", g));
        eq(reel(rid).get("gen_due").strs("id"), List.of(place.str("id")));   // changed: made again at the next Compile
        // each source's own options (as its search pop-up has them), checked, kept and used: Commons' kind of file
        JsonValue commons = gens.byId("wikimedia-commons");
        check(commons.truthy("options") && commons.get("options").any(o -> o.str("key").equals("type")), commons);
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("type", "gif"), JsonValue.obj("nope", 1), JsonValue.obj("minw", "wide"), JsonValue.obj("transparent", "yes")))
            check(Calls.post(imgs, JsonValue.obj("kind", "thing", "name", "Bad", "gen", JsonValue.obj("prompt", "x", "via", "wikimedia-commons", "options", bad))) == 400, bad);
        JsonValue rk = ok(imgs, JsonValue.obj("kind", "thing", "name", "Rocket", "gen", JsonValue.obj("prompt", "rocket", "via", "wikimedia-commons", "options", JsonValue.obj("type", "png", "minw", "100", "transparent", false))));
        check(rk.get("gen").get("options").str("type").equals("png"), rk);
        FakeCommons.BUSY = 1;   // Commons says "too many searches" once: the studio waits and asks again, and the card is made
        d = ok(imgs + "/" + rk.str("id") + "/generate");
        check(FakeCommons.BUSY == 0);
        check(Calls.image(d.str("id")).str("file").endsWith(".png"), d);   // only PNGs were searched
        // generated only when the card has none: a picture picked by hand is kept, never made again (even after a change)
        JsonValue hand = ok(imgs, JsonValue.obj("kind", "thing", "name", "Hand-picked"));
        ok(imgs + "/" + hand.str("id") + "/image?from_image=" + d.str("id"));
        hand = ok(imgs, JsonValue.obj("id", hand.str("id"), "gen", JsonValue.obj("prompt", "something else", "via", "wikimedia-commons")));
        check(hand.truthy("image") && hand.get("gen_due").isFalse() && !reel(rid).get("gen_due").strs("id").contains(hand.str("id")), hand);
        // a project's thing: its background removed first (a photo), the cut-out linked; due for a video only once a scene names it
        String pimgs = "/api/projects/" + p.str("id") + "/images";
        JsonValue th = ok(pimgs, JsonValue.obj("kind", "thing", "name", "Planet", "notes", "", "gen", JsonValue.obj("prompt", "planet", "via", "openverse-images", "cutout", JsonValue.obj("via", cut.str("id")))));
        check(!reel(rid).get("gen_due").strs("id").contains(th.str("id")));
        ok(clip, JsonValue.obj("images", JsonValue.obj("place", place.str("id"), "things", JsonValue.arr(th.str("id")))));
        JsonValue due = reel(rid).get("gen_due");
        check(due.byId(th.str("id")).str("owner").equals("project") && due.byId(th.str("id")).str("list").equals("images"), due);
        d = ok(pimgs + "/" + th.str("id") + "/generate");
        JsonValue cutimg = Calls.image(d.str("id"));   // (2026-12-03) the found picture, with its variant without a background
        JsonValue pcard = Calls.projectOf(p.str("id")).get("images").byId(th.str("id"));
        JsonValue cv = cutimg.get("variants").byId(pcard.str("variant"));
        check(pcard.get("library").is(d.str("id")) && cv.get("transparent").isTrue() && cv.truthy("cutout_by") && cv.str("source").startsWith("background removal"), pcard, cutimg);
        check(!cv.has("uncleaned") && !cv.has("cleaned"), "without the switch, no clean-up", cv);
        // (2026-12-29) Clean after removal in the settings: the cut-out is cleaned, its uncleaned file kept beside it
        JsonValue painter = ok("/api/local-models", base.with("name", "Gen painter", "role", "image", "port", Programs.freePort()));   // a square picture, as the stand-in remover's
        JsonValue th2 = ok(pimgs, JsonValue.obj("kind", "thing", "name", "Planet two", "notes", "", "gen", JsonValue.obj("prompt", "a planet", "via", painter.str("id"), "cutout", JsonValue.obj("via", cut.str("id"), "clean", true))));
        check(th2.get("gen").get("cutout").get("clean").isTrue() && !th.get("gen").get("cutout").has("clean"), th2);
        JsonValue d2 = ok(pimgs + "/" + th2.str("id") + "/generate");
        JsonValue cv2 = Calls.image(d2.str("id")).get("variants").byId(Calls.projectOf(p.str("id")).get("images").byId(th2.str("id")).str("variant"));
        check(cv2.has("uncleaned") && cv2.get("cleaned").get("strength").is(50) && cv2.str("cut_from").equals(Calls.image(d2.str("id")).str("file")), cv2);
        videoCard(rid, cid, vsc);
        hostileFiles(imgs);
        check(Calls.post(imgs + "/s-nope/generate", null) == 404);
        StandInModels.stopAndRemove(sc, vsc, cut, painter);
    }

    /**
     * (review 2026-12-11, 2026-12-15) A result's file is fetched only from the API's own server or over https from a public
     * address, and a redirect is checked the same way: here the files are said to be on "localhost" (not the API's own
     * 127.0.0.1) or sent there by a redirect, so none is fetched, each is one failed try, and the answer says why.
     */
    private static void hostileFiles(String imgs) {
        JsonValue card = ok(imgs, JsonValue.obj("kind", "thing", "name", "Far away", "gen", JsonValue.obj("prompt", "moon", "via", "wikimedia-commons", "tries", 2, "on_fail", "fail")));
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
        JsonValue ok = ok(url);   // and the stand-in's own files are still fetched
        check(ok.get("passed").isTrue(), ok);
    }

    /** A video card, kept small and short; a scene's background names the card. */
    private static void videoCard(String rid, String cid, JsonValue vsc) {
        String videos = "/api/reels/" + rid + "/videos";
        JsonValue vc = ok(videos, JsonValue.obj("name", "Clouds", "gen", JsonValue.obj("prompt", "clouds", "via", "wikimedia-commons-videos", "score", JsonValue.obj("via", vsc.str("id"), "threshold", 0.5))));
        check(vc.str("id").startsWith("v-") && vc.str("video").equals("") && vc.get("gen_due").isTrue(), vc);
        check(Calls.post(videos, JsonValue.obj("name", "Bad", "gen", JsonValue.obj("prompt", "x", "via", "wikimedia-commons"))) == 400);   // a picture search for a video
        eq(ok("/api/reels/" + rid + "/clips/" + cid, JsonValue.obj("bg", JsonValue.obj("video", vc.str("id")))).get("bg"), JsonValue.obj("video", vc.str("id")));
        JsonValue d = ok(videos + "/" + vc.str("id") + "/generate");
        JsonValue v = state().get("videos").byId(d.str("id"));
        check(v.str("quality").equals("480") && v.dbl("duration") <= 30.5 && v.get("tags").contains("auto generated") && v.str("source").equals("commons"), v);
        eq(reel(rid).get("videos").byId(vc.str("id")).get("video"), d.str("id"));
        testsupport.helpers.Api.delete(videos + "/" + vc.str("id"));
        check(!reel(rid).get("videos").strs("id").contains(vc.str("id")));
    }
}
