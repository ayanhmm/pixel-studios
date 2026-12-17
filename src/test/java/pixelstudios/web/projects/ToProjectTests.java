package pixelstudios.web.projects;

import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Api.newReel;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: to_project. */
final class ToProjectTests {
    private ToProjectTests() {}

    private static final byte[] SQ = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"#c63\"/></svg>"
            .getBytes(StandardCharsets.UTF_8);

    private static JsonValue proj(String pid) { return state().get("projects").byId(pid); }

    /** A new image card of the video, with a picture. */
    private static String card(String rid, String name) {
        JsonValue x = ok("/api/reels/" + rid + "/images", JsonValue.obj("kind", "thing", "name", name));
        Http.Res d = Http.raw("POST", "/api/reels/" + rid + "/images/" + x.str("id") + "/image", SQ, Map.of("X-Filename", "lamp.svg"));
        eq(d.status(), 200, d);
        return x.str("id");
    }

    private static boolean hasId(JsonValue list, String id) { return !list.isNull() && list.any(x -> x.str("id").equals(id)); }

    private static List<String> lamps(String pid) {
        return proj(pid).get("images").strs("name").stream().filter(n -> n.startsWith("TEST Lamp")).toList();
    }

    /**
     * (2026-12-08, owner) ⇪ Add to project on a video's own card (images, videos, BG elements): it moves to the project,
     * keeps its id so the video's scenes still use it (an image card's own picture moves into the project's folder); a name
     * the project already has is asked about: 409 until clash is "use" (scenes switch to the project's) or "both" ("Name (2)").
     */
    static void toProject(TestContext ctx) {
        JsonValue r = newReel("cinematic-nature", "TEST to project (delete me)", List.of("one", "two"));
        String rid = r.str("id"), pid = r.str("project");
        eq(r.get("clips").size(), 2);
        String c1 = r.get("clips").get(0).str("id"), c2 = r.get("clips").get(1).str("id");
        JsonValue elsBefore = proj(pid).opt("elements").truthy() ? proj(pid).get("elements") : JsonValue.arr();
        String a = card(rid, "TEST Lamp");
        ok("/api/reels/" + rid + "/clips/" + c1, JsonValue.obj("images", JsonValue.obj("things", JsonValue.arr(a))));
        JsonValue moved = ok("/api/reels/" + rid + "/to-project", JsonValue.obj("kind", "images", "id", a));
        check(moved.str("name").equals("TEST Lamp") && !moved.get("used").truthy(), moved);
        JsonValue pa = proj(pid).get("images").byId(a);
        check(pa.str("image").startsWith("media/images/project-images/" + pid + "/") && Files.isRegularFile(ctx.data.resolve(pa.str("image"))), pa);
        check(!hasId(reel(rid).opt("images"), a) && reel(rid).get("clips").get(0).get("images").get("things").is(List.of(a)));   // the scene still uses it
        // the same name again: asked, nothing changes until answered
        String b = card(rid, "TEST Lamp");
        ok("/api/reels/" + rid + "/clips/" + c2, JsonValue.obj("images", JsonValue.obj("things", JsonValue.arr(b))));
        Http.Res d = Http.call("POST", "/api/reels/" + rid + "/to-project", JsonValue.obj("kind", "images", "id", b));
        check(d.status() == 409 && d.json().get("clash").truthy() && d.json().str("project_card").equals(a) && d.json().str("name").equals("TEST Lamp"), d);
        check(reel(rid).get("images").any(x -> x.str("id").equals(b)));
        JsonValue both = ok("/api/reels/" + rid + "/to-project", JsonValue.obj("kind", "images", "id", b, "clash", "both"));
        check(both.str("name").equals("TEST Lamp (2)") && lamps(pid).equals(List.of("TEST Lamp", "TEST Lamp (2)")), both);
        String c = card(rid, "test lamp");   // names match whatever the case
        ok("/api/reels/" + rid + "/clips/" + c2, JsonValue.obj("images", JsonValue.obj("things", JsonValue.arr(c))));
        JsonValue use = ok("/api/reels/" + rid + "/to-project", JsonValue.obj("kind", "images", "id", c, "clash", "use"));
        check(use.str("used").equals("TEST Lamp") && reel(rid).get("clips").get(1).get("images").get("things").is(List.of(a)) && !hasId(reel(rid).opt("images"), c), use);
        check(!hasId(proj(pid).get("images"), c));
        // video cards and BG elements
        JsonValue v = ok("/api/reels/" + rid + "/videos", JsonValue.obj("name", "TEST Sea"));
        ok("/api/reels/" + rid + "/to-project", JsonValue.obj("kind", "videos", "id", v.get("id")));
        check(hasId(proj(pid).get("videos"), v.str("id")) && !hasId(reel(rid).opt("videos"), v.str("id")));
        JsonValue v2 = ok("/api/reels/" + rid + "/videos", JsonValue.obj("name", "TEST Sea"));
        eq(Http.call("POST", "/api/reels/" + rid + "/to-project", JsonValue.obj("kind", "videos", "id", v2.get("id"))).status(), 409);
        ok("/api/reels/" + rid + "/to-project", JsonValue.obj("kind", "videos", "id", v2.get("id"), "clash", "both"));
        ok("/api/reels/" + rid, JsonValue.obj("elements", JsonValue.arr(JsonValue.obj("name", "TEST stars", "element", "el-twinkle"))));
        ok("/api/reels/" + rid + "/to-project", JsonValue.obj("kind", "elements", "index", 0));
        check(proj(pid).get("elements").get(-1).str("name").equals("TEST stars") && !reel(rid).truthy("elements"), proj(pid).get("elements"));
        // what's refused
        refused(rid, JsonValue.obj("kind", "places", "id", a), 400);
        refused(rid, JsonValue.obj("kind", "images", "id", "s-nope"), 404);
        refused(rid, JsonValue.obj("kind", "elements", "index", 5), 404);
        refused(rid, JsonValue.obj("kind", "images", "id", a, "clash", "maybe"), 400);
        // tidy: the project as it was
        for (JsonValue x : proj(pid).get("images"))
            if (x.str("name").startsWith("TEST Lamp")) testsupport.helpers.Api.delete("/api/projects/" + pid + "/images/" + x.str("id"));
        for (JsonValue x : proj(pid).get("videos"))
            if (x.str("name").equals("TEST Sea")) testsupport.helpers.Api.delete("/api/projects/" + pid + "/videos/" + x.str("id"));
        ok("/api/projects", JsonValue.obj("id", pid, "elements", elsBefore));
        testsupport.helpers.Api.delete("/api/reels/" + rid);
    }

    private static void refused(String rid, JsonValue bad, int code) {
        eq(Http.call("POST", "/api/reels/" + rid + "/to-project", bad).status(), code, bad);
    }
}
