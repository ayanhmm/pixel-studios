package pixelstudios.web.videos;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.JsonValue;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Check.check;

/** Test group: clipping. */
final class ClippingTests {
    private ClippingTests() {}

    /** Clipping sites and projects: the long video's link, the moment to cut, and the credit line. */
    static void clipping(TestContext ctx) {
        JsonValue sites = Api.state().get("sites");
        check(sites.byId("opusclip").get("kind").is("clipping") && sites.byId("kling").get("kind").is("video"), sites);
        JsonValue mine = ok("/api/sites", JsonValue.obj("name", "My Clipper", "url", "https://clipper.example.com", "kind", "clipping"));
        check(mine.get("kind").is("clipping") && mine.truthy("custom"), mine);
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "Space Moments", "topic", "NASA launches", "site", "opusclip", "format", "vertical", "folder", "Clipping",
                "source_url", "https://www.nasa.gov/nasa-plus/", "credit", "Footage: NASA (public domain)", "clip_length", 40,
                "caption_template", "{title}\n\n{credit}"));
        check(p.get("folder").is("Clipping") && p.str("credit").startsWith("Footage") && p.get("clip_length").is(40), p);
        JsonValue r = Api.newReel(p.str("id"), "Booster catch", List.of("about 12:30-13:05: the booster is caught"),
                JsonValue.obj("source_url", "https://example.org/long-video", "credit", "Footage: NASA"));
        check(r.get("kind").is("clipping") && r.get("source_url").is("https://example.org/long-video"), r);
        String fp = r.get("clips").get(0).str("full_prompt");
        check(fp.contains("Source video: https://example.org/long-video") && fp.contains("Moment to cut: about 12:30-13:05") && fp.contains("about 40 seconds"), fp);
        ok("/api/reels/" + r.str("id"), JsonValue.obj("source_url", "https://example.org/other"));
        check(reel(r.str("id")).get("clips").get(0).str("full_prompt").contains("https://example.org/other"));
        // generation projects are unchanged
        JsonValue g = Api.newReel("cinematic-nature", "Gen check", List.of("a fox"));
        String gp = g.get("clips").get(0).str("full_prompt");
        check(g.get("kind").is("generation") && gp.contains("a fox") && !gp.contains("Source video"), g);
        for (JsonValue x : List.of(r, g)) Api.delete("/api/reels/" + x.str("id"));
        Api.delete("/api/projects/" + p.str("id"));
        Api.delete("/api/sites/" + mine.str("id"));
    }
}
