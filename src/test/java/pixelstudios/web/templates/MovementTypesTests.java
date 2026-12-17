package pixelstudios.web.templates;

import pixelstudios.web.catalog.Calls;
import pixelstudios.web.catalog.SecondStudio;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Fixtures;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Text;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Api.get;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: movement_types. */
final class MovementTypesTests {
    private MovementTypesTests() {}

    private static JsonValue nod(Object... first) {
        JsonValue m = JsonValue.obj(first);
        m.put("steps", JsonValue.arr(JsonValue.obj("part", "head", "kind", "nod")));
        return m;
    }

    private static JsonValue custom(JsonValue... movements) { return JsonValue.obj("moves", JsonValue.obj("custom", JsonValue.arr((Object[]) movements))); }

    private static JsonValue move(String id) { return JsonValue.obj("movement", id); }

    /**
     * 2026-12-03 (owner): movements and movable aspects are 2D ("rigged-2d") or 3D; a picture takes only its own type, a
     * picture with no named parts none; mismatches made before are taken off once on start, listed in a marker file.
     */
    static void movementTypes(TestContext ctx) {
        JsonValue mv = state().get("movements");
        check(mv.byId("m-head-bob").str("type").equals("rigged-2d") && mv.byId("talk").str("type").equals("rigged-2d") && mv.byId("m3d-bow").str("type").equals("3d"),
                mv.list().stream().limit(5).map(v -> v.str("id") + " " + v.opt("type")).toList());
        JsonValue asp = get("/api/aspects").get("aspects");
        check(asp.byId("head").str("type").equals("rigged-2d") && asp.byId("index-l").str("type").equals("3d") && asp.byId("body").str("type").equals("3d")
                && asp.byId("f-mouth-open").str("type").equals("3d") && asp.byId("f-eye-closure-r").str("type").equals("3d"), asp.strs("id").stream().limit(5).toList());
        check(Calls.post("/api/aspects", JsonValue.obj("id", "head", "type", "3d")) == 400);
        JsonValue own = ok("/api/movements", nod("name", "TEST type own"));
        check(own.str("type").equals("rigged-2d"), own);
        JsonValue three = ok("/api/movements", nod("name", "TEST type three", "type", "3d"));
        check(three.str("type").equals("3d") && Calls.post("/api/movements", JsonValue.obj("id", three.str("id"), "type", "rigged-2d")) == 400);
        check(Calls.post("/api/movements", nod("name", "TEST type bad", "type", "4d")) == 400);
        JsonValue rigged = ok("/api/images/code", JsonValue.obj("name", "TEST type rigged", "svg", Fixtures.RIGGED, "tags", JsonValue.arr("thing")));
        JsonValue plain = ok("/api/images/code", JsonValue.obj("name", "TEST type plain", "svg", Fixtures.RIGGED.replace("ps-", "q-"), "tags", JsonValue.arr("thing")));
        ok("/api/images/" + rigged.str("id"), custom(move(own.str("id"))));
        Object[][] refused = {{rigged, "m3d-bow", "3D objects"}, {rigged, three.str("id"), "3D objects"}, {plain, own.str("id"), "no named parts"}};
        for (Object[] one : refused) {
            JsonValue img = (JsonValue) one[0];
            Http.Res d = Http.call("POST", "/api/images/" + img.str("id"), custom(move((String) one[1])));
            check(d.status() == 400 && d.error().contains((String) one[2]), img.str("name"), one[1], d);
        }
        Path glb = Media.testGlb(ctx);
        if (glb != null) on3dModel(glb, three.str("id"));
        oldStudio(ctx);
        for (JsonValue i : List.of(rigged, plain)) Api.delete("/api/images/" + i.str("id") + "?force=1");
        for (JsonValue m : List.of(own, three)) Api.delete("/api/movements/" + m.str("id"));
    }

    /** A 3D model takes 3D movements only. */
    private static void on3dModel(Path glb, String three) {
        JsonValue up = Api.okRaw("/api/3d-player/upload?name=Typed", glb);
        String png = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==";
        JsonValue im = ok("/api/3d-player/models", JsonValue.obj("name", "TEST type 3d", "file", up.str("file"), "poster", png));
        String image = "/api/images/" + im.str("id");
        ok(image, custom(move("m3d-bow"), move(three)));
        Http.Res d = Http.call("POST", image, custom(move("m-head-bob")));
        check(d.status() == 400 && d.error().contains("drawn (2D)"), d);
        Api.delete(image + "?force=1");
    }

    /** A studio from before: a drawn picture carrying a 3D movement loses it once on start, and says so. */
    private static void oldStudio(TestContext ctx) {
        SecondStudio s = new SecondStudio(ctx, "types", "types server", "java", "-cp", TestEnvironment.classes(), "pixelstudios.app.Main");
        JsonValue made = JsonValue.obj();
        s.run(() -> {
            Api.Other a = s.call("POST", "/api/images/code", JsonValue.obj("name", "Old bird", "svg", Fixtures.RIGGED, "tags", JsonValue.arr("thing")));
            check(a.status() == 200, a);
            made.put("id", a.json().str("id"));
        });
        List<Path> found = s.filesNamed(made.str("id") + ".json");
        check(!found.isEmpty(), "no record of the picture");
        Path rec = found.get(0);
        JsonValue r = Text.json(rec).with("moves", JsonValue.obj("custom", JsonValue.arr(JsonValue.obj("movement", "m3d-bow", "speed", 2), JsonValue.obj("movement", "m-head-bob"))));
        Text.write(rec, r.toString());
        Path marker = s.data.resolve("settings/movement-types.json");
        check(Files.exists(marker));
        try {
            Files.delete(marker);   // as a studio from before this change
        } catch (IOException e) {
            throw new AssertionError("cannot delete " + marker + ": " + e);
        }
        s.run(() -> {
            JsonValue img = s.call("GET", "/api/state").json().get("images").byId(made.str("id"));
            eq(img.get("moves").get("custom"), JsonValue.arr(JsonValue.obj("movement", "m-head-bob")), img.get("moves"));
            JsonValue m = Text.json(marker);
            check(m.get("removed").get(0).str("name").equals("Bow") && m.get("removed").get(0).get("was").is(JsonValue.obj("movement", "m3d-bow", "speed", 2)), m);
        });
    }
}
