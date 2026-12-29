package pixelstudios.web.catalog;

import testsupport.helpers.Api;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Programs;
import testsupport.helpers.TestContext;
import testsupport.helpers.Text;

import java.nio.file.Files;
import java.nio.file.Path;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Test group: cutout_clean (2026-12-29). Remove background without clean is as before (no clean-up fields, the
 * remover's own file); with {@code clean} the cut-out is cleaned and the uncleaned file kept in the same variant; an
 * earlier cut-out is cleaned afterwards (look first, then save, again into the same variant), and goes back to the
 * uncleaned version; without its original it says so. The pixel work itself: unit test {@code CutoutCleanTest}.
 */
final class CutoutCleanTests {
    private CutoutCleanTests() {}

    static void cutoutClean(TestContext ctx) throws Exception {
        JsonValue base = StandInModels.base(ctx, "stand-in-clean");
        Text.write(ctx.data.resolve("models/stand-in-clean/colorkey"), "");
        JsonValue cut = ok("/api/local-models", base.with("name", "Stand-in remover", "role", "cutout", "port", Programs.freePort()));
        Path pic = ctx.tmp().resolve("ball.png");   // a dark ball on near-white, a few stray grey dots
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=0xFAFAFA:s=120x120,format=rgba", "-vf",
            "drawbox=x=30:y=30:w=60:h=60:color=0x202830@1:t=fill,drawbox=x=5:y=5:w=2:h=2:color=0x707070@1:t=fill,drawbox=x=110:y=8:w=2:h=2:color=0x707070@1:t=fill", "-frames:v", "1", pic);
        JsonValue im = Api.okRaw("/api/images/upload?name=Ball", pic);
        String iid = im.str("id"), cutout = "/api/images/" + iid + "/cutout", clean = cutout + "/clean";

        // off: exactly as before
        JsonValue plain = ok(cutout, JsonValue.obj("via", cut.str("id")));
        JsonValue v0 = plain.get("image").get("variants").byId(plain.str("variant"));
        check(!plain.has("cleaned") && !v0.has("uncleaned") && !v0.has("cleaned") && !v0.has("cut_from") && v0.get("cutout_by").is(cut.str("id")), plain);
        check(Calls.post(cutout, JsonValue.obj("via", cut.str("id"), "clean", false)) == 200);   // false is off too
        JsonValue off2 = Calls.image(iid).get("variants").find(x -> x.str("name").equals("No background 2"));
        check(!off2.has("uncleaned") && !off2.has("cleaned"), off2);

        // on: cleaned, the uncleaned file kept beside it in the same variant
        JsonValue on = ok(cutout, JsonValue.obj("via", cut.str("id"), "clean", JsonValue.obj("strength", 60)));
        JsonValue v1 = on.get("image").get("variants").byId(on.str("variant"));
        check(on.get("cleaned").has("specks") && v1.has("uncleaned") && !v1.str("uncleaned").equals(v1.str("file"))
            && v1.get("cleaned").get("strength").is(60) && v1.str("cut_from").equals(Calls.image(iid).str("file")), on);
        check(Files.isRegularFile(ctx.data.resolve(v1.str("uncleaned"))) && Files.isRegularFile(ctx.data.resolve(v1.str("file"))));
        check(on.get("cleaned").num("specks") >= 2, "the two stray dots went: " + on.get("cleaned"));

        // an earlier cut-out: a look first (nothing saved), then saved, then saved again into the same variant
        String vid = plain.str("variant");
        JsonValue look = ok(clean, JsonValue.obj("variant", vid, "strength", 40, "preview", true, "max", 60));
        check(look.str("url").startsWith("data:image/png;base64,") && !Calls.image(iid).get("variants").byId(vid).has("cleaned"), look.str("url").length());
        JsonValue saved = ok(clean, JsonValue.obj("variant", vid, "strength", 40));
        JsonValue v2 = saved.get("image").get("variants").byId(vid);
        String raw = v0.str("file"), first = v2.str("file");
        check(v2.str("uncleaned").equals(raw) && !first.equals(raw) && v2.get("cleaned").get("strength").is(40), v2);
        JsonValue again = ok(clean, JsonValue.obj("variant", vid, "strength", 90)).get("image").get("variants").byId(vid);
        check(again.str("uncleaned").equals(raw) && !again.str("file").equals(first) && !Files.exists(ctx.data.resolve(first)), again);   // the first cleaned file went
        eq(Calls.image(iid).get("variants").size(), 3, "no new variant for each clean-up");
        // back to the uncleaned version
        JsonValue back = ok(clean, JsonValue.obj("variant", vid, "undo", true)).get("image").get("variants").byId(vid);
        check(back.str("file").equals(raw) && !back.has("uncleaned") && !back.has("cleaned") && !Files.exists(ctx.data.resolve(again.str("file"))), back);

        // finished by hand (Erase and Bring back): the page's PNG kept into the same variant, marked edited
        Path drawn = ctx.tmp().resolve("drawn.png"), flat = ctx.tmp().resolve("flat.jpg"), wide = ctx.tmp().resolve("wide.png");
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=black@0.0:s=120x120,format=rgba", "-vf", "drawbox=x=40:y=40:w=40:h=40:color=0x202830@1:t=fill", "-frames:v", "1", drawn);
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=red:s=120x120", "-frames:v", "1", flat);
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=black@0.0:s=240x120,format=rgba", "-frames:v", "1", wide);
        String brushed = cutout + "/brushed?variant=" + vid + "&strength=35";
        JsonValue hand = Api.okRaw(brushed, drawn).get("image").get("variants").byId(vid);
        check(hand.str("uncleaned").equals(raw) && hand.get("cleaned").truthy("edited") && hand.get("cleaned").get("strength").is(35) && Files.isRegularFile(ctx.data.resolve(hand.str("file"))), hand);
        check(Http.upload(brushed, flat).status() == 400 && Http.upload(brushed, wide).status() == 400, "a picture without see-through parts, or another shape, is refused");
        check(Http.upload(cutout + "/brushed?variant=" + Calls.image(iid).str("variant_id"), drawn).status() == 400);
        // deleting a cleaned cut-out takes its uncleaned file to the Bin too
        JsonValue v3 = ok(clean, JsonValue.obj("variant", vid)).get("image").get("variants").byId(vid);
        check(Http.call("DELETE", "/api/images/" + iid + "/variants/" + vid).status() == 200);
        check(!Files.exists(ctx.data.resolve(v3.str("uncleaned"))) && !Files.exists(ctx.data.resolve(v3.str("file"))), v3);
        vid = on.str("variant");
        // refusals: not a cut-out, no such variant, the original gone
        check(Calls.post(clean, JsonValue.obj("variant", Calls.image(iid).str("variant_id"))) == 400);
        check(Calls.post(clean, JsonValue.obj("variant", "v-none")) == 404);
        check(Calls.post("/api/images/i-none/cutout/clean", JsonValue.obj("variant", vid)) == 404);
        Files.move(ctx.data.resolve(Calls.image(iid).str("file")), ctx.tmp().resolve("moved-away"));
        Http.Res gone = Http.call("POST", clean, JsonValue.obj("variant", vid, "preview", true));
        check(gone.status() == 409 && gone.has("original picture is no longer there"), gone);
        StandInModels.stopAndRemove(cut);
    }
}
