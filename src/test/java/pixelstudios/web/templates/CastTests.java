package pixelstudios.web.templates;

import static testsupport.helpers.Steps.times;
import static testsupport.helpers.Steps.refused;
import static testsupport.helpers.Steps.projectNow;
import static testsupport.helpers.Steps.post;
import static testsupport.helpers.Steps.ids;
import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Api.ok;
import java.util.Set;
import java.util.Map;
import java.util.List;
import java.util.LinkedHashMap;
import testsupport.helpers.Steps;
import testsupport.helpers.Proc;
import testsupport.helpers.J;
import testsupport.helpers.Http;
import testsupport.helpers.Ctx;
import testsupport.helpers.Api;

/** A template's cast, the parts drawings can have, and each member's own settings. Test groups: cast_and_aspects, cast_settings, cast_layers. */
final class CastTests {
    private CastTests() {}

    private static J step(String part, String kind) { return J.obj("part", part, "kind", kind); }
    /** Each of these casts is refused for this template. */
    private static void refusedCasts(String tid, List<J> casts) {
        for (J bad : casts) eq(post("/api/templates", J.obj("id", tid, "cast", bad)), 400, bad);
    }
    /**
     * 2026-11-30 (night): Movable aspects (the parts drawings can have); movements' ways for kinds of picture (on
     * built-in ones too) and a picture's own way (an override); a template's cast (up to 3 characters, things).
     */
    static void castAndAspects(Ctx ctx) {
        Map<String, J> asp = new LinkedHashMap<>();
        for (J a : state().get("aspects")) asp.put(a.str("id"), a);
        check(asp.keySet().containsAll(Set.of("head", "mouth", "arm-l", "tail", "wing-l", "glow"))
                && ids(asp.get("mouth").get("positions")).stream().limit(2).toList().equals(List.of("closed", "open")), asp.keySet());   // (more since 2026-12-01: faces)
        refused("/api/aspects", List.of(J.obj("id", "Bad Id", "name", "x", "tags", J.arr("thing")), J.obj("id", "trunk", "name", "", "tags", J.arr("thing")),
                J.obj("id", "trunk", "name", "Trunk", "tags", J.arr("animal")), J.obj("id", "trunk", "name", "Trunk", "tags", J.arr("character"), "pivot", "middle"),
                J.obj("id", "trunk", "name", "Trunk", "tags", J.arr("character"), "positions", J.arr(J.obj("id", "up", "name", "Up")))));
        J tr = ok("/api/aspects", J.obj("id", "ps-trunk", "name", "Trunk", "description", "An elephant's trunk", "tags", J.arr("character", "animal"), "pivot", "top",
                "positions", J.arr(J.obj("id", "down", "name", "Down"), J.obj("id", "up", "name", "Up", "note", "raised"))));
        check(tr.str("id").equals("trunk") && tr.get("builtin").isFalse() && tr.get("positions").size() == 2 && ids(state().get("aspects")).contains("trunk"), tr);
        eq(Http.call("DELETE", "/api/aspects/head").status(), 400);
        Api.delete("/api/aspects/trunk");
        // ways for kinds of picture: on a built-in movement (only its ways), and on yours
        eq(post("/api/movements", J.obj("id", "walk", "name", "x")), 400);
        eq(post("/api/movements", J.obj("id", "walk", "variants", J.arr(J.obj("tags", J.arr(), "steps", J.arr(step("leg-l", "swing")))))), 400);
        J w = ok("/api/movements", J.obj("id", "walk", "variants", J.arr(J.obj("tags", J.arr("animal"),
                "steps", J.arr(step("leg-l", "swing"), step("leg-r", "swing").with("mirror", true))))));
        check(w.get("variants").get(0).get("tags").is(List.of("animal")) && w.str("action").equals("walk") && w.get("builtin").isTrue(), w);
        eq(state().get("movements").byId("walk").get("variants"), w.get("variants"));
        check(!ok("/api/movements", J.obj("id", "walk", "variants", J.arr())).has("variants"));
        J m = ok("/api/movements", J.obj("name", "TEST waddle", "steps", J.arr(step("leg-l", "swing")),
                "variants", J.arr(J.obj("tags", J.arr("bird"), "steps", J.arr(step("wing-l", "swing")), "when", "talking"))));
        eq(m.get("variants").get(0).str("when"), "talking");
        // a picture's own way (overrides the catalog's), on a movement and on a built-in action
        String rig = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><g id=\"ps-head\"><circle cx=\"5\" cy=\"3\" r=\"2\"/></g><g id=\"ps-leg-l\"><rect width=\"1\" height=\"3\"/></g></svg>";
        J im = ok("/api/images/code", J.obj("name", "TEST waddler", "svg", rig, "tags", "bird"));
        String iid = im.str("id"), mid = m.str("id");
        eq(post("/api/images/" + iid, J.obj("moves", J.obj("custom", J.arr(J.obj("movement", mid, "steps", J.arr(step("head", "fly"))))))), 400);
        im = ok("/api/images/" + iid, J.obj("moves", J.obj("moves", J.obj("walk", J.obj("steps", J.arr(step("leg-l", "bob")))),
                "custom", J.arr(J.obj("movement", mid, "steps", J.arr(step("head", "pulse"), step("head", "swing")))))));
        check(im.get("moves").get("custom").get(0).get("steps").get(1).str("kind").equals("swing")
                && im.get("moves").get("moves").get("walk").get("steps").get(0).str("kind").equals("bob"), im);
        Api.delete("/api/images/" + iid);
        Api.delete("/api/movements/" + mid);
        // a template's cast
        J t = ok("/api/templates", J.obj("name", "TEST cast", "from", "story-card"));
        String tid = t.str("id");
        refusedCasts(tid, List.of(J.obj("characters", times(J.obj(), 21)), J.obj("characters", J.arr(J.obj("x", 251))),
                J.obj("characters", J.arr(J.obj("block", "no-such"))), J.obj("characters", J.arr(J.obj("block", "slow-zoom-in"))),
                J.obj("things", J.obj("size", 5)), J.obj("crowd", 1)));
        J t2 = ok("/api/templates", J.obj("id", tid, "cast", J.obj("characters", J.arr(J.obj("x", 20), J.obj("faces", "left"), J.obj("size", 40, "lift", 10, "delay", 1.5)),
                "things", J.obj("size", 150, "max", 2))));
        check(t2.get("needs").num("characters") == 3 && t2.get("cast").get("things").num("max") == 2 && t2.get("cast").get("characters").get(2).num("lift") == 10, t2);
        check(!ok("/api/templates", J.obj("id", tid, "cast", null)).has("cast"));
        Api.delete("/api/templates/" + tid);
    }
    /**
     * 2026-11-30 (late night): renderers apart from generators; built-in movable aspects changed and put back; a
     * template's characters and things each with their own settings, and its own instructions; project documents with
     * audios and instructions.
     */
    static void castSettings(Ctx ctx) {
        int port = Proc.freePort();
        Steps.mkdirs(ctx.data.resolve("models").resolve("test-render"));
        J rm = ok("/api/local-models", J.obj("name", "TEST renderer", "role", "render", "type", "service", "start", "true", "port", port, "health", "/health", "folder", "test-render"));
        J site = state().get("sites").byId(rm.str("id"));
        check(site.str("kind").equals("render") && rm.str("show_in").equals("render"), site, rm);
        J p = ok("/api/projects", J.obj("name", "TEST on a renderer", "site", rm.str("id"), "format", "vertical"));   // a project can still be made on it
        eq(p.str("site"), rm.str("id"));
        Steps.deleteProject(p);
        Api.delete("/api/local-models/" + rm.str("id"));
        // a built-in movable aspect, changed and put back
        J h = ok("/api/aspects", J.obj("id", "head", "name", "Head (mine)", "description", "x", "tags", J.arr("character", "animal"), "pivot", "centre"));
        check(h.get("builtin").isTrue() && h.get("edited").isTrue() && h.str("name").equals("Head (mine)"), h);
        eq(state().get("aspects").byId("head").str("pivot"), "centre");
        J d = Api.delete("/api/aspects/head");
        check(d.get("aspect").str("name").equals("Head") && !d.get("aspect").has("edited"), d);
        eq(Http.call("DELETE", "/api/aspects/head").status(), 400);
        // each character and thing its own; the template's own instructions
        J t = ok("/api/templates", J.obj("name", "TEST each", "from", "story-card"));
        String tid = t.str("id");
        refusedCasts(tid, List.of(J.obj("characters", J.arr(J.obj("moves", J.arr("talk")))), J.obj("characters", J.arr(J.obj("moves", J.arr("no-such")))),
                J.obj("characters", J.arr(J.obj("settings", "fast"))), J.obj("things", J.obj("items", J.arr(J.obj("move", "fly")))),
                J.obj("things", J.obj("items", J.arr(J.obj("x", 260))))));   // (x -150–250 since 2026-12-01)
        J t2 = ok("/api/templates", J.obj("id", tid, "cast", J.obj("characters", J.arr(J.obj("settings", J.obj("enter", 1.2), "moves", J.arr("m-head-bob"))),
                "things", J.obj("items", J.arr(J.obj("x", 30, "y", 70, "size", 20, "move", "spin", "delay", 2), J.obj()))),
                "instructions_own", "A calm explainer: the host talks, one prop spins."));
        check(t2.get("cast").get("characters").get(0).get("moves").is(List.of("m-head-bob"))
                && t2.get("cast").get("things").get("items").get(0).str("move").equals("spin"), t2);
        check(t2.str("instructions").startsWith("A calm explainer") && t2.str("instructions_own").startsWith("A calm explainer"));
        eq(post("/api/templates", J.obj("id", tid, "instructions_own", "x".repeat(6001))), 400);
        check(!ok("/api/templates", J.obj("id", tid, "instructions_own", "")).has("instructions_own"));
        Api.delete("/api/templates/" + tid);
        // a project document: its audio and its own instructions
        J aud = state().get("audio").truthy() ? state().get("audio").get(0) : null;
        J project = J.obj("name", "TEST doc project", "site", "kling");
        if (aud != null) project.put("audios", J.arr(aud.str("name"), "No such sound"));
        project.put("instructions", J.arr(J.obj("title", "Hindi only", "text", "Narration in Hindi for this project."), J.obj("title", "")));
        J doc = J.obj("format", "pixel-studios-project", "version", 1, "project", project);
        J c = ok("/api/projects/import", J.obj("doc", doc));
        List<String> found = ids(c.get("issues"));
        check(found.contains("project.instructions[1]") && (aud == null || found.contains("project.audios[1]")), found);
        J a = ok("/api/projects/import", J.obj("doc", doc, "apply", true));
        String pid = a.get("project").str("id");
        J g = Api.get("/api/instructions?project=" + pid);
        eq(g.get("instructions").strs("title"), List.of("Hindi only"), g);
        if (aud != null) eq(projectNow(pid).get("audios"), List.of(aud.str("id")));
        Api.delete("/api/instructions/" + g.get("instructions").get(0).str("id"));
    }
    /**
     * 2026-11-30 (owner's 3 points): each cast member's own turn, see-through and order (the template's Layers), a thing's
     * own block settings, more ways in and out, how they speed up, facing the way it goes.
     */
    static void castLayers(Ctx ctx) {
        J t = ok("/api/templates", J.obj("name", "TEST each", "from", "story-card"));
        String tid = t.str("id");
        Steps.refusedCasts(tid, List.of(Steps.chr(J.obj("rotate", 200)), Steps.chr(J.obj("opacity", 0)), Steps.chr(J.obj("z", "front")), Steps.thing(J.obj("settings", J.obj("size", 50))),
                Steps.thing(J.obj("settings", "x")), Steps.chr(J.obj("enter", J.obj("style", "teleport"))), Steps.chr(J.obj("enter", J.obj("style", "bounce", "ease", "wobbly"))),
                Steps.chr(J.obj("path", J.obj("points", J.arr(Steps.point(1, 1), Steps.point(9, 1)), "duration", 2, "face", "yes")))));
        J cast = J.obj(
                "characters", J.arr(J.obj("x", 30, "lift", 5, "rotate", -12, "opacity", 80, "z", 3, "enter", J.obj("style", "bounce", "ease", "springy"),
                        "exit", J.obj("style", "fall", "at", 0.5, "duration", 0.8, "ease", "snappy"),
                        "path", J.obj("points", J.arr(Steps.point(10, 0), Steps.point(90, 0), Steps.point(40, 0)), "duration", 4, "mode", "pingpong", "ease", "linear", "face", true))),
                "things", J.obj("count", 2, "items", J.arr(J.obj("rotate", 15, "z", 1,
                        "settings", J.obj("enter", "fade", "backing", "card", "backing_colour", "#ffeeaa", "amount", 6),
                        "enter", J.obj("style", "wipe"), "exit", J.obj("style", "pop-out")))));
        J t2 = ok("/api/templates", J.obj("id", tid, "cast", cast));
        eq(t2.get("cast"), cast, t2.get("cast"));
        Api.delete("/api/templates/" + tid);
    }
}
