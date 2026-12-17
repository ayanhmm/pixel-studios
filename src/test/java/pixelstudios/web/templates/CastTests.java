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
import testsupport.helpers.Programs;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Http;
import testsupport.helpers.TestContext;
import testsupport.helpers.Api;

/** A template's cast, the parts drawings can have, and each member's own settings. Test groups: cast_and_aspects, cast_settings, cast_layers. */
final class CastTests {
    private CastTests() {}

    private static JsonValue step(String part, String kind) { return JsonValue.obj("part", part, "kind", kind); }
    /** Each of these casts is refused for this template. */
    private static void refusedCasts(String tid, List<JsonValue> casts) {
        for (JsonValue bad : casts) eq(post("/api/templates", JsonValue.obj("id", tid, "cast", bad)), 400, bad);
    }
    /**
     * 2026-11-30 (night): Movable aspects (the parts drawings can have); movements' ways for kinds of picture (on
     * built-in ones too) and a picture's own way (an override); a template's cast (up to 3 characters, things).
     */
    static void castAndAspects(TestContext ctx) {
        Map<String, JsonValue> asp = new LinkedHashMap<>();
        for (JsonValue a : state().get("aspects")) asp.put(a.str("id"), a);
        check(asp.keySet().containsAll(Set.of("head", "mouth", "arm-l", "tail", "wing-l", "glow"))
                && ids(asp.get("mouth").get("positions")).stream().limit(2).toList().equals(List.of("closed", "open")), asp.keySet());   // (more since 2026-12-01: faces)
        refused("/api/aspects", List.of(JsonValue.obj("id", "Bad Id", "name", "x", "tags", JsonValue.arr("thing")), JsonValue.obj("id", "trunk", "name", "", "tags", JsonValue.arr("thing")),
                JsonValue.obj("id", "trunk", "name", "Trunk", "tags", JsonValue.arr("animal")), JsonValue.obj("id", "trunk", "name", "Trunk", "tags", JsonValue.arr("character"), "pivot", "middle"),
                JsonValue.obj("id", "trunk", "name", "Trunk", "tags", JsonValue.arr("character"), "positions", JsonValue.arr(JsonValue.obj("id", "up", "name", "Up")))));
        JsonValue tr = ok("/api/aspects", JsonValue.obj("id", "ps-trunk", "name", "Trunk", "description", "An elephant's trunk", "tags", JsonValue.arr("character", "animal"), "pivot", "top",
                "positions", JsonValue.arr(JsonValue.obj("id", "down", "name", "Down"), JsonValue.obj("id", "up", "name", "Up", "note", "raised"))));
        check(tr.str("id").equals("trunk") && tr.get("builtin").isFalse() && tr.get("positions").size() == 2 && ids(state().get("aspects")).contains("trunk"), tr);
        eq(Http.call("DELETE", "/api/aspects/head").status(), 400);
        Api.delete("/api/aspects/trunk");
        // ways for kinds of picture: on a built-in movement (only its ways), and on yours
        eq(post("/api/movements", JsonValue.obj("id", "walk", "name", "x")), 400);
        eq(post("/api/movements", JsonValue.obj("id", "walk", "variants", JsonValue.arr(JsonValue.obj("tags", JsonValue.arr(), "steps", JsonValue.arr(step("leg-l", "swing")))))), 400);
        JsonValue w = ok("/api/movements", JsonValue.obj("id", "walk", "variants", JsonValue.arr(JsonValue.obj("tags", JsonValue.arr("animal"),
                "steps", JsonValue.arr(step("leg-l", "swing"), step("leg-r", "swing").with("mirror", true))))));
        check(w.get("variants").get(0).get("tags").is(List.of("animal")) && w.str("action").equals("walk") && w.get("builtin").isTrue(), w);
        eq(state().get("movements").byId("walk").get("variants"), w.get("variants"));
        check(!ok("/api/movements", JsonValue.obj("id", "walk", "variants", JsonValue.arr())).has("variants"));
        JsonValue m = ok("/api/movements", JsonValue.obj("name", "TEST waddle", "steps", JsonValue.arr(step("leg-l", "swing")),
                "variants", JsonValue.arr(JsonValue.obj("tags", JsonValue.arr("bird"), "steps", JsonValue.arr(step("wing-l", "swing")), "when", "talking"))));
        eq(m.get("variants").get(0).str("when"), "talking");
        // a picture's own way (overrides the catalog's), on a movement and on a built-in action
        String rig = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><g id=\"ps-head\"><circle cx=\"5\" cy=\"3\" r=\"2\"/></g><g id=\"ps-leg-l\"><rect width=\"1\" height=\"3\"/></g></svg>";
        JsonValue im = ok("/api/images/code", JsonValue.obj("name", "TEST waddler", "svg", rig, "tags", "bird"));
        String iid = im.str("id"), mid = m.str("id");
        eq(post("/api/images/" + iid, JsonValue.obj("moves", JsonValue.obj("custom", JsonValue.arr(JsonValue.obj("movement", mid, "steps", JsonValue.arr(step("head", "fly"))))))), 400);
        im = ok("/api/images/" + iid, JsonValue.obj("moves", JsonValue.obj("moves", JsonValue.obj("walk", JsonValue.obj("steps", JsonValue.arr(step("leg-l", "bob")))),
                "custom", JsonValue.arr(JsonValue.obj("movement", mid, "steps", JsonValue.arr(step("head", "pulse"), step("head", "swing")))))));
        check(im.get("moves").get("custom").get(0).get("steps").get(1).str("kind").equals("swing")
                && im.get("moves").get("moves").get("walk").get("steps").get(0).str("kind").equals("bob"), im);
        Api.delete("/api/images/" + iid);
        Api.delete("/api/movements/" + mid);
        // a template's cast
        JsonValue t = ok("/api/templates", JsonValue.obj("name", "TEST cast", "from", "story-card"));
        String tid = t.str("id");
        refusedCasts(tid, List.of(JsonValue.obj("characters", times(JsonValue.obj(), 21)), JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("x", 251))),
                JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("block", "no-such"))), JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("block", "slow-zoom-in"))),
                JsonValue.obj("things", JsonValue.obj("size", 5)), JsonValue.obj("crowd", 1)));
        JsonValue t2 = ok("/api/templates", JsonValue.obj("id", tid, "cast", JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("x", 20), JsonValue.obj("faces", "left"), JsonValue.obj("size", 40, "lift", 10, "delay", 1.5)),
                "things", JsonValue.obj("size", 150, "max", 2))));
        check(t2.get("needs").num("characters") == 3 && t2.get("cast").get("things").num("max") == 2 && t2.get("cast").get("characters").get(2).num("lift") == 10, t2);
        check(!ok("/api/templates", JsonValue.obj("id", tid, "cast", null)).has("cast"));
        Api.delete("/api/templates/" + tid);
    }
    /**
     * 2026-11-30 (late night): renderers apart from generators; built-in movable aspects changed and put back; a
     * template's characters and things each with their own settings, and its own instructions; project documents with
     * audios and instructions.
     */
    static void castSettings(TestContext ctx) {
        int port = Programs.freePort();
        Steps.mkdirs(ctx.data.resolve("models").resolve("test-render"));
        JsonValue rm = ok("/api/local-models", JsonValue.obj("name", "TEST renderer", "role", "render", "type", "service", "start", "true", "port", port, "health", "/health", "folder", "test-render"));
        JsonValue site = state().get("sites").byId(rm.str("id"));
        check(site.str("kind").equals("render") && rm.str("show_in").equals("render"), site, rm);
        JsonValue p = ok("/api/projects", JsonValue.obj("name", "TEST on a renderer", "site", rm.str("id"), "format", "vertical"));   // a project can still be made on it
        eq(p.str("site"), rm.str("id"));
        Steps.deleteProject(p);
        Api.delete("/api/local-models/" + rm.str("id"));
        // a built-in movable aspect, changed and put back
        JsonValue h = ok("/api/aspects", JsonValue.obj("id", "head", "name", "Head (mine)", "description", "x", "tags", JsonValue.arr("character", "animal"), "pivot", "centre"));
        check(h.get("builtin").isTrue() && h.get("edited").isTrue() && h.str("name").equals("Head (mine)"), h);
        eq(state().get("aspects").byId("head").str("pivot"), "centre");
        JsonValue d = Api.delete("/api/aspects/head");
        check(d.get("aspect").str("name").equals("Head") && !d.get("aspect").has("edited"), d);
        eq(Http.call("DELETE", "/api/aspects/head").status(), 400);
        // each character and thing its own; the template's own instructions
        JsonValue t = ok("/api/templates", JsonValue.obj("name", "TEST each", "from", "story-card"));
        String tid = t.str("id");
        refusedCasts(tid, List.of(JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("moves", JsonValue.arr("talk")))), JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("moves", JsonValue.arr("no-such")))),
                JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("settings", "fast"))), JsonValue.obj("things", JsonValue.obj("items", JsonValue.arr(JsonValue.obj("move", "fly")))),
                JsonValue.obj("things", JsonValue.obj("items", JsonValue.arr(JsonValue.obj("x", 260))))));   // (x -150–250 since 2026-12-01)
        JsonValue t2 = ok("/api/templates", JsonValue.obj("id", tid, "cast", JsonValue.obj("characters", JsonValue.arr(JsonValue.obj("settings", JsonValue.obj("enter", 1.2), "moves", JsonValue.arr("m-head-bob"))),
                "things", JsonValue.obj("items", JsonValue.arr(JsonValue.obj("x", 30, "y", 70, "size", 20, "move", "spin", "delay", 2), JsonValue.obj()))),
                "instructions_own", "A calm explainer: the host talks, one prop spins."));
        check(t2.get("cast").get("characters").get(0).get("moves").is(List.of("m-head-bob"))
                && t2.get("cast").get("things").get("items").get(0).str("move").equals("spin"), t2);
        check(t2.str("instructions").startsWith("A calm explainer") && t2.str("instructions_own").startsWith("A calm explainer"));
        eq(post("/api/templates", JsonValue.obj("id", tid, "instructions_own", "x".repeat(6001))), 400);
        check(!ok("/api/templates", JsonValue.obj("id", tid, "instructions_own", "")).has("instructions_own"));
        Api.delete("/api/templates/" + tid);
        // a project document: its audio and its own instructions
        JsonValue aud = state().get("audio").truthy() ? state().get("audio").get(0) : null;
        JsonValue project = JsonValue.obj("name", "TEST doc project", "site", "kling");
        if (aud != null) project.put("audios", JsonValue.arr(aud.str("name"), "No such sound"));
        project.put("instructions", JsonValue.arr(JsonValue.obj("title", "Hindi only", "text", "Narration in Hindi for this project."), JsonValue.obj("title", "")));
        JsonValue doc = JsonValue.obj("format", "pixel-studios-project", "version", 1, "project", project);
        JsonValue c = ok("/api/projects/import", JsonValue.obj("doc", doc));
        List<String> found = ids(c.get("issues"));
        check(found.contains("project.instructions[1]") && (aud == null || found.contains("project.audios[1]")), found);
        JsonValue a = ok("/api/projects/import", JsonValue.obj("doc", doc, "apply", true));
        String pid = a.get("project").str("id");
        JsonValue g = Api.get("/api/instructions?project=" + pid);
        eq(g.get("instructions").strs("title"), List.of("Hindi only"), g);
        if (aud != null) eq(projectNow(pid).get("audios"), List.of(aud.str("id")));
        Api.delete("/api/instructions/" + g.get("instructions").get(0).str("id"));
    }
    /**
     * 2026-11-30 (owner's 3 points): each cast member's own turn, see-through and order (the template's Layers), a thing's
     * own block settings, more ways in and out, how they speed up, facing the way it goes.
     */
    static void castLayers(TestContext ctx) {
        JsonValue t = ok("/api/templates", JsonValue.obj("name", "TEST each", "from", "story-card"));
        String tid = t.str("id");
        Steps.refusedCasts(tid, List.of(Steps.chr(JsonValue.obj("rotate", 200)), Steps.chr(JsonValue.obj("opacity", 0)), Steps.chr(JsonValue.obj("z", "front")), Steps.thing(JsonValue.obj("settings", JsonValue.obj("size", 50))),
                Steps.thing(JsonValue.obj("settings", "x")), Steps.chr(JsonValue.obj("enter", JsonValue.obj("style", "teleport"))), Steps.chr(JsonValue.obj("enter", JsonValue.obj("style", "bounce", "ease", "wobbly"))),
                Steps.chr(JsonValue.obj("path", JsonValue.obj("points", JsonValue.arr(Steps.point(1, 1), Steps.point(9, 1)), "duration", 2, "face", "yes")))));
        JsonValue cast = JsonValue.obj(
                "characters", JsonValue.arr(JsonValue.obj("x", 30, "lift", 5, "rotate", -12, "opacity", 80, "z", 3, "enter", JsonValue.obj("style", "bounce", "ease", "springy"),
                        "exit", JsonValue.obj("style", "fall", "at", 0.5, "duration", 0.8, "ease", "snappy"),
                        "path", JsonValue.obj("points", JsonValue.arr(Steps.point(10, 0), Steps.point(90, 0), Steps.point(40, 0)), "duration", 4, "mode", "pingpong", "ease", "linear", "face", true))),
                "things", JsonValue.obj("count", 2, "items", JsonValue.arr(JsonValue.obj("rotate", 15, "z", 1,
                        "settings", JsonValue.obj("enter", "fade", "backing", "card", "backing_colour", "#ffeeaa", "amount", 6),
                        "enter", JsonValue.obj("style", "wipe"), "exit", JsonValue.obj("style", "pop-out")))));
        JsonValue t2 = ok("/api/templates", JsonValue.obj("id", tid, "cast", cast));
        eq(t2.get("cast"), cast, t2.get("cast"));
        Api.delete("/api/templates/" + tid);
    }
}
