package addontests.covermaker;

import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.Env;
import testsupport.helpers.Http;
import testsupport.helpers.J;
import testsupport.helpers.Text;

import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;

/** Test group: cover_maker. */
final class CoverMakerTests {
    private CoverMakerTests() {}

    private static final String TEMPLATES = "/api/cover-maker/templates";

    private static Set<String> templateIds() { return Support.set(Api.get(TEMPLATES).get("templates"), "id"); }

    private static J named(J layout) { return J.obj("name", "TEST cover", "layout", layout); }

    /**
     * The cover maker add-on (2026-12-09): cover templates (built in, yours, into Recently deleted and back), its page
     * files served, the button in a video's YouTube thumbnail panel, and a cover saved through the thumbnail route as an
     * undoable step.
     */
    static void coverMaker(Ctx ctx) {
        J tp = Api.get(TEMPLATES).get("templates");
        Map<String, J> ids = Support.by(tp, "id");
        List<String> builtIn = List.of("cv-big-title", "cv-hero", "cv-face-off", "cv-band", "cv-trio");
        check(ids.keySet().containsAll(builtIn) && builtIn.stream().allMatch(k -> ids.get(k).truthy("builtin")), ids.keySet());
        J lay = ids.get("cv-hero").get("layout").copy();
        J title = lay.get("title"), spot = J.obj("x", 1, "y", 2, "h", 50);
        for (J bad : List.of(named(lay.with("bg", "sky")), named(lay.with("dim", 90)),
                named(lay.with("chars", J.arr(spot, spot, spot, spot))),
                named(lay.with("title", title.with("color", "red"))),
                named(lay.with("title", title.with("size", 50))),
                named(lay.with("chars", J.arr(spot.with("turn", 3)))),
                J.obj("name", "Big title", "layout", lay), J.obj("name", "", "layout", lay), J.obj("id", "cv-hero", "name", "Mine"), named(lay).with("x", 1))) {
            Http.Res e = Support.post(TEMPLATES, bad);
            check(e.status() == 400, bad, e);
        }
        // (2026-12-09, owner: "allow specifying a rotation angle") a character place may be turned: rot, -180 to 180 degrees
        J c0 = lay.get("chars").get(0);
        for (Object badRot : new Object[] {181, -181, "30", true}) {
            Http.Res e = Support.post(TEMPLATES, J.obj("name", "TEST rot", "layout", lay.with("chars", J.arr(c0.with("rot", badRot)))));
            check(e.status() == 400 && e.error().contains("rot"), badRot, e);
        }
        List<J> chars = new ArrayList<>(lay.get("chars").list());
        chars.set(0, c0.with("rot", -25));
        J turned = ok(TEMPLATES, J.obj("name", "TEST rot", "layout", lay.with("chars", chars)));
        check(turned.get("layout").get("chars").get(0).get("rot").is(-25), turned);
        Api.delete(TEMPLATES + "/" + turned.str("id"));
        J mine = ok(TEMPLATES, named(lay.with("dim", 55)));
        check(mine.str("id").startsWith("cv-") && mine.get("layout").get("dim").is(55) && !mine.truthy("builtin"), mine);
        J dup = ok(TEMPLATES, J.obj("from", "cv-face-off"));
        check(dup.str("name").equals("Face-off (mine)") && dup.get("layout").is(ids.get("cv-face-off").get("layout")), dup);
        check(Files.isRegularFile(ctx.data.resolve("cover-maker/templates/" + mine.str("id") + ".json")));
        check(Support.status("DELETE", TEMPLATES + "/cv-hero", null) == 400);
        Api.delete(TEMPLATES + "/" + mine.str("id"));
        check(!templateIds().contains(mine.str("id")));
        J item = Api.get("/api/bin").get("items").find(x -> x.str("kind").equals("cover-template") && x.get("meta").opt("id").is(mine.str("id")));
        ok("/api/bin/restore", J.obj("ids", J.arr(item.str("id"))));
        check(templateIds().contains(mine.str("id")));
        for (J t : List.of(mine, dup)) Api.delete(TEMPLATES + "/" + t.str("id"));
        page();
        thumbnail();
    }

    /** Its page part is served and loaded; the studio's thumbnail panel opens it (or says who to ask). */
    private static void page() {
        Http.Res js = Support.get("/addons/cover-maker/page/covers.js");
        check(js.status() == 200 && js.has("ADDONS[\"cover-maker\"]"), js.status());
        check(state().get("addons").any(a -> a.str("id").equals("cover-maker")));
        String app = Api.pageSource();
        check(app.contains("id=\"th-cover\"") && app.contains("needAddOn(\"cover-maker\")?.open(r)") && app.contains("\"cover-maker\": { name: \"Cover maker\""));
        String cmjs = Api.addonSource("cover maker");   // (2026-12-09, "allow both") the second way: a still of a scene, drawn by sceneDoc
        for (String part : List.of("const segBar =", "data-pane=\"tpl\"", "data-pane=\"chars\"", "data-pane=\"title\"", "data-pane=\"bg\"", "styleTitle(st.layout)", "restyle(root, st.layout)"))   // (2026-12-09) the pop-ups in tabs and cards
            check(cmjs.contains(part), part);
        check(Text.read(Env.ROOT.resolve("user-additional-features/cover maker/page/cover-maker.css")).contains(".cvm-card"));
        for (String part : List.of("class=\"cvm-who\"", "const rotField =", "slot.rot", "wireRot(root", "ed.onPick"))   // (2026-12-09) one character's form at a time, and a turn angle
            check(cmjs.contains(part), part);
        check(cmjs.contains("data-way=\"scene\"") && cmjs.contains("async function sceneStill(") && cmjs.contains("sceneDoc(parts.slots") && cmjs.contains("subtitles: false")
                && cmjs.contains("class=\"cvm-fit\""), "scene way");
    }

    /** A cover saved as the thumbnail: the second one says which it replaced (undo brings that back). */
    private static void thumbnail() {
        J p = ok("/api/projects", J.obj("name", "Cover Test", "site", "kling"));
        J r = Api.newReel(p.str("id"), "A cover for this", List.of("a fox"));
        byte[] png = Base64.getDecoder().decode(Support.TINY_PNG);
        String upload = "/api/reels/" + r.str("id") + "/thumbnail/upload";
        Http.Res a = Support.raw(upload, png, "cover.png");
        check(a.status() == 200 && !a.json().truthy("thumb_was"), a);
        Http.Res b = Support.raw(upload, png, "cover.png");
        check(b.status() == 200 && b.json().truthy("thumb_was"), b);
        Api.delete("/api/reels/" + r.str("id"));
        Api.delete("/api/projects/" + p.str("id"));
    }
}
