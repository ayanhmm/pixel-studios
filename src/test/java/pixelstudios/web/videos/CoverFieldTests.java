package pixelstudios.web.videos;

import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.Env;
import testsupport.helpers.Http;
import testsupport.helpers.J;
import testsupport.helpers.Text;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collections;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: cover_field. */
final class CoverFieldTests {
    private CoverFieldTests() {}

    /** A body the studio must refuse, and words its error must have. */
    private record Bad(Object body, String why) {}

    private static J size(int w, int h) { return J.obj("w", w, "h", h); }

    /** A copy of the layout with its first character changed (and only the second one kept beside it). */
    private static J chars(J lay, Object... change) {
        return lay.with("chars", J.arr(lay.get("chars").get(0).with(change), lay.get("chars").get(1)));
    }

    private static J oneChar(J lay, Object... change) { return lay.with("chars", J.arr(lay.get("chars").get(0).with(change))); }

    /**
     * (2026-12-09, owner: cover sizes, drag and drop, "make sure these settings are also present in import/export/duplicate…",
     * a Thumbnails tab, a character's variant and pose) Cover templates with a size, a background box and posed characters; a
     * video's cover design (its cover field) checked, kept, exported with names and scene numbers, and brought back on import
     * (a copy of the video included); wrong ones refused or left out with a note; the Thumbnails tab and the page's parts.
     */
    static void coverField(Ctx ctx) {
        J pose2 = Api.get("/api/poses").get("poses").find(q -> !q.has("type") || q.get("type").is("rigged-2d"));
        J templates = Api.get("/api/cover-maker/templates").get("templates");
        J lay = templates.find(t -> t.get("id").is("cv-face-off")).get("layout").copy();
        J tall = chars(lay, "pose", pose2.get("id")).with("bgbox", J.obj("x", -10, "y", 0, "w", 120, "h", 100));
        J mine = ok("/api/cover-maker/templates", J.obj("name", "TEST tall cover", "size", size(1080, 1920), "layout", tall));
        check(mine.get("size").is(size(1080, 1920)) && mine.get("layout").get("chars").get(0).get("pose").is(pose2.get("id"))
                && mine.get("layout").get("bgbox").get("w").is(120), mine);
        for (Bad bad : List.of(new Bad(J.obj("size", size(100, 720)), "width"), new Bad(J.obj("size", J.obj("w", 1280.5, "h", 720)), "whole number"),
                new Bad(J.obj("size", size(1280, 720).with("x", 1)), "size has"),
                new Bad(J.obj("layout", oneChar(lay, "pic", "img-1")), "template keeps no picture"),
                new Bad(J.obj("layout", oneChar(lay, "pose", "no-such-pose")), "no pose"),
                new Bad(J.obj("layout", lay.with("bgbox", J.obj("x", 0, "y", 0, "w", 5, "h", 100))), "background's w"),
                new Bad(J.obj("layout", lay.with("fit", "zoom")), "fit is"))) {
            J body = J.obj("name", "TEST bad cover", "layout", lay);
            J change = (J) bad.body();
            for (String k : change.keys()) body.put(k, change.get(k));
            Http.Res e = Http.call("POST", "/api/cover-maker/templates", body);
            check(e.status() == 400 && e.error().contains(bad.why()), change, e);
        }
        J dup = ok("/api/cover-maker/templates", J.obj("from", mine.get("id"), "name", "TEST tall copy"));
        check(dup.get("size").is(mine.get("size")) && dup.get("layout").is(mine.get("layout")), dup);
        // a video's cover design: checked, kept, null takes it off
        J p = ok("/api/projects", J.obj("name", "Cover Field Test", "site", "kling"));
        J r = Api.newReel(p.str("id"), "The fox and the lantern", List.of("a fox", "the woods"));
        String rid = r.str("id"), base = "/api/reels/" + rid;
        J fox = ok(base + "/images", J.obj("kind", "character", "name", "Fox"));
        J clips = reel(rid).get("clips");
        J cover = J.obj("way", "scene", "template", "cv-face-off", "size", size(1080, 1350).with("preset", "ig-portrait"),
                "layout", chars(lay, "pic", fox.get("id"), "pose", pose2.get("id")),
                "title", "Lantern night", "frame", 2.5, "scene", J.obj("clip", clips.get(1).get("id"), "at", 1.2, "fit", "whole"));
        for (Bad bad : List.of(new Bad(cover.with("way", "film"), "cover.way"), new Bad(cover.with("colour", 1), "unknown part 'colour'"),
                new Bad(cover.with("size", size(9000, 720)), "cover.size"),
                new Bad(cover.with("scene", J.obj("clip", clips.get(0).get("id"), "at", 900)), "cover.scene.at"), new Bad(cover.with("title", "x".repeat(121)), "cover.title"),
                new Bad(cover.with("layout", cover.get("layout").with("dim", 99)), "cover.layout"), new Bad(cover.with("frame", -1), "cover.frame"),
                new Bad(cover.without("scene"), "which scene"))) {
            Http.Res e = Http.call("POST", base, J.obj("cover", bad.body()));
            check(e.status() == 400 && e.error().contains(bad.why()), bad.why(), e);
        }
        check(!reel(rid).has("cover"));
        ok(base, J.obj("cover", cover));
        eq(reel(rid).get("cover"), cover, reel(rid).opt("cover"));
        // more covers of the same video: named, at most 10, kept, exported and read back
        J shorts = cover.without("scene", "template").with("way", "layout", "size", size(1080, 1920).with("preset", "yt-shorts"), "name", "Shorts");
        for (Bad bad : List.of(new Bad(J.arr(shorts.with("name", "")), "needs a name"), new Bad(J.of(Collections.nCopies(11, shorts)), "at most 10"),
                new Bad(J.arr(shorts.with("way", "film")), "covers[1]"), new Bad("x", "list"))) {
            Http.Res e = Http.call("POST", base, J.obj("covers", bad.body()));
            check(e.status() == 400 && e.error().contains(bad.why()), bad.why(), e);
        }
        ok(base, J.obj("covers", J.arr(shorts)));
        eq(reel(rid).get("covers"), J.arr(shorts), reel(rid).opt("covers"));
        // exported with the picture's name and the scene's number; read back into a copy of the video (Another video's way)
        J doc = Api.get(base + "/export");
        J dc = doc.get("cover");
        check(dc.get("layout").get("chars").get(0).get("pic").is("Fox") && dc.get("scene").get("clip").is(2) && dc.get("size").get("preset").is("ig-portrait"), dc);
        J copy = doc.copy();
        if (copy.truthy("scenes"))
            for (J x : copy.get("scenes")) x.remove("id");
        J chk = ok("/api/reels/import", J.obj("doc", copy, "project_id", p.get("id"), "apply", false));
        check(!chk.has("issues") || chk.get("issues").filter(i -> i.opt("where").is("cover")).isEmpty(), chk.opt("issues"));
        J made = ok("/api/reels/import", J.obj("doc", copy, "project_id", p.get("id"), "apply", true));
        String nid = made.truthy("id") ? made.str("id") : made.get("reel").str("id");
        J got = reel(nid);
        J fox2 = got.get("images").find(x -> x.get("name").is("Fox"));
        check(got.get("covers").get(0).get("name").is("Shorts") && got.get("covers").get(0).get("layout").get("chars").get(0).get("pic").is(fox2.get("id")), got.opt("covers"));
        J gc = got.get("cover");
        check(gc.get("layout").get("chars").get(0).get("pic").is(fox2.get("id")) && gc.get("scene").get("clip").is(got.get("clips").get(1).get("id"))
                && gc.get("title").is("Lantern night"), got.opt("cover"));
        // a document's wrong cover: a note, the video keeps what it had
        J bad = doc.with("cover", doc.get("cover").with("way", "film"));
        J res = ok(base + "/import", J.obj("doc", bad, "apply", true));
        check(coverNote(res, "cover.way"), res.opt("issues"));
        eq(reel(rid).get("cover"), cover);
        J gone = doc.with("cover", doc.get("cover").with("layout", oneChar(doc.get("cover").get("layout"), "pic", "Nobody")));
        res = ok(base + "/import", J.obj("doc", gone, "apply", true));
        check(coverNote(res, "Nobody") && !reel(rid).get("cover").get("layout").get("chars").get(0).has("pic"), res.opt("issues"));
        ok(base, J.obj("cover", null, "covers", null));
        check(!reel(rid).has("cover") && !reel(rid).has("covers"));
        pageParts();
        for (J x : List.of(mine, dup)) Api.delete("/api/cover-maker/templates/" + x.str("id"));
        for (String x : List.of(rid, nid)) Api.delete("/api/reels/" + x);
        Api.delete("/api/projects/" + p.str("id"));
        // the drawing desk's character sheet (Happy, Sad, Angry as the face's own parts; only the Side view a variant): its button, the wiring and the pieces
        String desk = Api.addonSource("drawing desk");
        for (String part : List.of("dk-sheet", "async function characterSheet(", "function setFace(", "function sideView(", "[\"Happy\"", "[\"Sad\"", "[\"Angry\"", "SHEET_VIEW = [\"Side view\""))
            check(desk.contains(part), part);
        check(Api.pageSource().contains("wireDeskPanel(pane, x, (msg) => again(msg))"));
    }

    /** The import's answer has a note about the cover with these words. */
    private static boolean coverNote(J res, String words) {
        return res.has("issues") && res.get("issues").any(i -> i.opt("where").is("cover") && i.has("problem") && i.str("problem").contains(words));
    }

    private static void pageParts() {
        // the format and the agents' docs say what it is
        J fmt = Text.json(Env.ROOT.resolve("static/video-format.json"));
        check(fmt.get("properties").has("cover") && fmt.get("properties").get("cover").str("description").contains("ig-portrait"));
        Path agents = Env.ROOT.resolve("user-additional-features/agent autopilot/agents");
        check(Text.read(agents.resolve("video-json.md")).contains("cover") && Text.read(agents.resolve("api.md")).contains("cover?"));
        // Branding → Thumbnails: the tab, its icon, ADDON_ASK without the add-on; the page's sizes, drag, variant and pose
        String app = Api.pageSource();
        check(app.contains("[\"thumbnails\", \"Thumbnails\", \"thumbnails\"") && app.contains("function renderThumbnails()") && afterRender(app).contains("ADDON_ASK"));
        check(Files.isRegularFile(Env.ROOT.resolve("static/icons/thumbnails.svg")));
        String cmjs = Api.addonSource("cover maker");
        for (String part : List.of("\"yt-shorts\", \"YouTube Shorts / Reels cover\", 1080, 1920", "\"ig-post\", \"Instagram post\", 1080, 1080",
                "\"ig-portrait\", \"Instagram portrait\", 1080, 1350", "\"fb-link\", \"Facebook / X link\", 1200, 630", "\"pin\", \"Pinterest pin\", 1000, 1500",
                "function wireDrag(", "class=\"cvm-var\"", "class=\"cvm-pose\"", "async function posed2d(", "async function posed3d(", "async function thumbs(",
                "body.cover = d", "cvm-cover-add"))
            check(cmjs.contains(part), part);
    }

    /** The first 900 characters after "function renderThumbnails()" (up to the next one). */
    private static String afterRender(String app) {
        String after = app.split("function renderThumbnails\\(\\)", -1)[1];
        return after.substring(0, Math.min(900, after.length()));
    }
}
