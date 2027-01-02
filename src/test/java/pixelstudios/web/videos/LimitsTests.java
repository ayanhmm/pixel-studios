package pixelstudios.web.videos;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;

import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: limits. */
final class LimitsTests {
    private LimitsTests() {}

    /** Site limits (defaults, the owner's own), usage counted from what arrives, and site icons (logos kept with the app). */
    static void limits(TestContext ctx) {
        JsonValue k = VideoHelp.site("kling");
        check(k.get("limit").get("count").is(6) && k.get("limit").get("per").is("day") && !k.get("limit_own").truthy() && k.get("icon").is("/graphics/site-logos/kling.png"), k);
        eq(Http.call("GET", "/graphics/site-logos/kling.png").status(), 200);
        for (JsonValue bad : List.of(JsonValue.obj("count", -1, "per", "day"), JsonValue.obj("count", 2, "per", "year"), JsonValue.obj("count", 1.5, "per", "day")))
            eq(VideoHelp.post("/api/sites/kling/limit", bad), 400, bad);
        JsonValue d = ok("/api/sites/kling/limit", JsonValue.obj("count", 2, "per", "hour"));
        eq(d.get("limit"), JsonValue.obj("count", 2, "per", "hour"));
        long u0 = d.num("used");   // earlier tests may have downloaded from Kling this hour
        eq(ok("/api/sites/kling/usage", JsonValue.obj("add", 1)).get("used"), u0 + 1);
        eq(VideoHelp.post("/api/sites/kling/usage", JsonValue.obj("add", 5)), 400);
        k = VideoHelp.site("kling");
        check(k.get("used").is(u0 + 1) && k.truthy("limit_own"), k);
        // a clip arriving from the site counts too
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Lim", "topic", "t", "site", "kling", "format", "vertical"));
        JsonValue r = Api.newReel(p.str("id"), "Lim", List.of("a"));
        String rid = r.str("id");
        ok("/api/reels/" + rid + "/clips/" + r.get("clips").get(0).str("id") + "/await");
        Api.sleep(1.1);
        Path f = VideoHelp.drop(ctx.data.resolve("downloads/lim_kling.mp4"), Media.makeVideo(ctx.tmp().resolve("lim.mp4"), 540, 960, 1, true, 30));
        Media.tag(f, "blob:https://app.klingai.com/x");
        Api.waitFor(() -> VideoHelp.clip(rid, 0).get("status").is("ready"), "kling pick-up");
        eq(VideoHelp.site("kling").get("used"), u0 + 2);
        ok("/api/sites/kling/usage", JsonValue.obj("add", -1));
        ok("/api/sites/kling/limit", JsonValue.obj("reset", true));
        eq(VideoHelp.site("kling").get("limit").get("count"), 6);
        // the owner's own icon, then back to the logo
        Path pic = VideoHelp.picture(ctx.tmp().resolve("icon.png"), "color=c=blue:s=64x64");
        Http.Res up = VideoHelp.send("/api/sites/kling/icon", pic, "icon.png");
        check(up.status() == 200 && up.json().str("icon").startsWith("/user-data/connections/site-icons/"), up);
        eq(Http.call("GET", up.json().str("icon")).status(), 200);
        Api.delete("/api/sites/kling/icon");
        eq(VideoHelp.site("kling").get("icon"), "/graphics/site-logos/kling.png");
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + p.str("id"));
    }
}
