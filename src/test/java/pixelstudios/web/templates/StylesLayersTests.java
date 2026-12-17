package pixelstudios.web.templates;

import static testsupport.helpers.Steps.times;
import static testsupport.helpers.Steps.refused;
import static testsupport.helpers.Steps.projectNow;
import static testsupport.helpers.Steps.post;
import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Api.ok;
import java.util.Set;
import java.util.List;
import java.util.ArrayList;
import testsupport.helpers.Text;
import testsupport.helpers.Steps;
import testsupport.helpers.JsonValue;
import testsupport.helpers.TestContext;
import testsupport.helpers.Api;

/** Creation styles and a scene's layers. Test group: styles_and_layers. */
final class StylesLayersTests {
    private StylesLayersTests() {}

    /**
     * 2026-11-30 (owner's 4 points): any number of characters and things; Creation style (styles under headers, a
     * project's picks, what agents read); a scene's layers (place, size, turn, see-through, front/back, hidden).
     */
    static void stylesAndLayers(TestContext ctx) {
        // any number of characters and things (up to 20 and 30)
        JsonValue t = ok("/api/templates", JsonValue.obj("name", "TEST crowd", "from", "story-card"));
        String tid = t.str("id");
        List<JsonValue> seven = new ArrayList<>();
        for (int i = 0; i < 7; i++) seven.add(JsonValue.obj());
        JsonValue t2 = ok("/api/templates", JsonValue.obj("id", tid, "cast", JsonValue.obj("characters", seven, "things", JsonValue.obj("count", 25, "items", times(JsonValue.obj("x", 10), 25))),
                "needs_own", JsonValue.obj("characters", 7)));
        check(t2.get("cast").get("characters").size() == 7 && t2.get("cast").get("things").num("count") == 25, t2.get("cast"));
        eq(post("/api/templates", JsonValue.obj("id", tid, "needs_own", JsonValue.obj("characters", 21))), 400);
        Api.delete("/api/templates/" + tid);
        // creation style: headers, cards, samples, a project's picks
        JsonValue st = state();
        check(st.get("style_headers").contains("Visual style") && st.get("styles").isList(), st.opt("style_headers"));
        JsonValue sm = Api.get("/api/styles/samples").get("samples");
        check(sm.size() >= 12 && sm.get(0).keys().containsAll(Set.of("header", "title", "text", "have")), sm.get(0));
        refused("/api/styles", List.of(JsonValue.obj("header", "Visual style", "title", "", "text", "x"), JsonValue.obj("header", "Visual style", "title", "A", "text", ""),
                JsonValue.obj("header", "", "title", "A", "text", "x")));
        JsonValue a = ok("/api/styles", JsonValue.obj("header", "Visual style", "title", "TEST cel", "text", "Flat cel colours, crisp outlines."));
        JsonValue b = ok("/api/styles", JsonValue.obj("header", "Narration & tone", "title", "TEST warm", "text", "Like a grandparent telling a story."));
        String aid = a.str("id");
        check(aid.startsWith("cs-") && a.str("by").equals("you"), a);
        JsonValue h = ok("/api/styles/headers", JsonValue.obj("name", "TEST lettering")).get("headers");
        check(h.get(-1).is("TEST lettering") && post("/api/styles/headers", JsonValue.obj("name", "TEST lettering")) == 400);
        eq(post("/api/styles/headers/rename", JsonValue.obj("from", "Visual style", "to", "x")), 400);   // built in
        JsonValue lt = ok("/api/styles", JsonValue.obj("header", "TEST lettering", "title", "TEST brush", "text", "Brush lettering."));
        eq(post("/api/styles/headers/remove", JsonValue.obj("name", "TEST lettering")), 400);   // not while it has styles
        JsonValue p = Steps.project("TEST styled");
        String pid = p.str("id");
        for (Object bad : List.of(JsonValue.obj("Visual style", "cs-nope"), JsonValue.obj("Visual style", b.str("id")), "x"))
            eq(post("/api/projects", JsonValue.obj("id", pid, "styles", bad)), 400, bad);
        ok("/api/projects", JsonValue.obj("id", pid, "styles", JsonValue.obj("Visual style", aid, "Narration & tone", b.str("id"), "TEST lettering", lt.str("id"))));
        String txt = Api.get("/api/instructions?project=" + pid).str("enabled_text");
        check(txt.contains("## Creation style") && txt.contains("Visual style: TEST cel") && txt.contains("Flat cel colours"), txt);
        String lib = Text.read(ctx.data.resolve("work").resolve("creation-styles.md"));
        check(lib.contains("TEST cel") && lib.contains("## Narration & tone"), lib.substring(0, Math.min(300, lib.length())));
        ok("/api/styles/headers/rename", JsonValue.obj("from", "TEST lettering", "to", "TEST letters"));   // a header renamed: the project's pick follows
        JsonValue pr = projectNow(pid);
        check(pr.get("styles").opt("TEST letters").is(lt.str("id")) && !pr.get("styles").has("TEST lettering"), pr.get("styles"));
        eq(post("/api/styles/" + aid, JsonValue.obj("header", "Colour & light")), 400);   // picked under Visual style: can't move
        ok("/api/styles/" + aid, JsonValue.obj("text", "Flat cel colours, thick outlines."));
        check(Api.get("/api/instructions?project=" + pid).str("enabled_text").contains("thick outlines"));
        Api.delete("/api/styles/" + aid);   // deleted: the project's pick goes too
        pr = projectNow(pid);
        check(!pr.get("styles").has("Visual style"), pr.get("styles"));
        for (JsonValue x : List.of(b, lt)) Api.delete("/api/styles/" + x.str("id"));
        check(!projectNow(pid).has("styles"));
        ok("/api/styles/headers/remove", JsonValue.obj("name", "TEST letters"));
        // a scene's layers, and more characters than its template shows
        JsonValue r = Api.newReel(pid, "TEST layers", List.of("a"));
        String base = "/api/reels/" + r.str("id") + "/clips/" + r.get("clips").get(0).str("id");
        for (JsonValue bad : List.of(Steps.layers("characters.0", JsonValue.obj("rotate", 200)), Steps.layers("things.0", JsonValue.obj("opacity", 0)), Steps.layers("sky", JsonValue.obj()),
                Steps.layers("characters.0", JsonValue.obj("spin", 1)), Steps.layers("characters.0", JsonValue.obj("y", 90)), Steps.layers("things.0", JsonValue.obj("hide", "yes")),
                Steps.layers("things.0", JsonValue.obj("z", 120)), JsonValue.obj("layers", "x")))
            eq(post(base, JsonValue.obj("images", bad)), 400, bad);
        JsonValue lay = JsonValue.obj("characters.0", JsonValue.obj("x", 30, "y", 5, "size", 70, "rotate", -10, "opacity", 80, "z", 2), "things.12", JsonValue.obj("hide", true, "z", 1), "things.1", JsonValue.obj());
        JsonValue x = ok(base, JsonValue.obj("images", JsonValue.obj("layers", lay)));
        eq(x.get("images").get("layers"), JsonValue.obj("characters.0", lay.get("characters.0"), "things.12", lay.get("things.12")), x.get("images"));   // empty ones left out
        ok(base, JsonValue.obj("images", JsonValue.obj("morphs", JsonValue.obj("characters.11", JsonValue.obj("flip", true)))));   // morphs for more than 3 characters / 10 things too
        Steps.drop(r, p);
    }
}
