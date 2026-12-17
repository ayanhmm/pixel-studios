package pixelstudios.web.basics;

import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Api.ok;
import java.util.Map;
import java.util.List;
import java.nio.file.Path;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import testsupport.helpers.standins.Mock;
import testsupport.helpers.Text;
import testsupport.helpers.Steps;
import testsupport.helpers.Media;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Http;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.TestContext;
import testsupport.helpers.Api;

/** What comes from outside can't harm the studio: links, origins, ids, deep JSON, markup. Test groups: web_safety, deep_json, no_outside_markup. */
final class WebSafetyTests {
    private WebSafetyTests() {}

    /** Code review 2026-12-02 #33: very deep JSON is refused, not a crash. */
    static void deepJson(TestContext ctx) {
        String deep = "[".repeat(5000) + "]".repeat(5000);
        Http.Res d = Http.raw("POST", "/api/settings", deep.getBytes(StandardCharsets.UTF_8), Map.of("Content-Type", "application/json"));
        check(d.status() == 400 && d.json().opt("error").is("Bad JSON"), d);
        check(Api.get("/api/watcher").num("scans") >= 0);
    }
    /**
     * Code review 2026-12-02, fixes 9, 10, 12 and 16: only web links from Openverse; only the studio's own page (its
     * port too) and JSON sent as JSON; ids that name files are plain; a title cut at an emoji still makes files.
     */
    static void webSafety(TestContext ctx) {
        // 9: links that aren't web addresses are dropped
        JsonValue res = Api.get("/api/openverse/images/search?q=jslink").get("results").get(0);
        check(res.str("landing").isEmpty() && res.str("license_url").isEmpty() && res.str("creator_url").isEmpty(), res);
        // 10: a page from another port on this Mac is not the studio; a body that isn't sent as JSON is refused
        eq(Steps.from("http://localhost:9999", "TEST rv2 a").status(), 403);
        eq(Steps.from("http://evil.example", "TEST rv2 b").status(), 403);
        Http.Res own = Steps.from("http://127.0.0.1:" + TestEnvironment.PORT, "TEST rv2 c");
        eq(own.status(), 200, own);
        Api.delete("/api/library/" + own.json().str("id"));
        int st = Http.raw("POST", "/api/library", Steps.caption("TEST rv2 d").toString().getBytes(StandardCharsets.UTF_8),
                Map.of("Content-Type", "text/plain; x=json")).status();
        eq(st, 415, st);
        check(!state().get("library").any(x -> x.str("name").equals("TEST rv2 d")));
        // 12: ids that name files: letters, digits, - and _ only
        Http.Res d = Http.call("POST", "/api/sites", JsonValue.obj("id", "../../rv2-site", "name", "RV2", "url", "https://example.org/x"));
        eq(d.status(), 400, d);
        d = Http.call("POST", "/api/projects", JsonValue.obj("id", "../rv2", "name", "RV2", "topic", "t", "site", "kling", "format", "vertical"));
        eq(d.status(), 400, d);
        check(!Files.exists(ctx.data.resolve("rv2-site.json")) && Steps.rglob(ctx.data, "rv2.json").isEmpty());
        // 16: a title whose 60th character is half of an emoji: its clip's file is still made
        JsonValue pr = Steps.project("TEST rv2 p");
        String title = "a".repeat(59) + "🐆 part 2";
        JsonValue r = Api.newReel(pr.str("id"), title, List.of("a"));
        JsonValue c = Api.importAndWait(r, 0, ctx.tall);
        check(Files.exists(ctx.data.resolve(c.str("original"))), c.str("original"));
        Steps.drop(r, pr);
    }
    /**
     * Code review 2026-12-08 #32: no markup from a shared drawing-desk pack, a 3D character's spec or an outside
     * API's numbers reaches the page.
     */
    static void noOutsideMarkup(TestContext ctx) {
        // a drawing desk pack with a handler in a shape and markup in its viewBox
        Path pack = TestEnvironment.ROOT.resolve("user-additional-features").resolve("drawing desk").resolve("user-readymade-shapes").resolve("zz-rv32.json");
        Text.write(pack, JsonValue.obj("name", "RV32", "for", JsonValue.arr("character"), "categories", JsonValue.arr(JsonValue.obj("name", "Bad", "viewBox", "0 0 10 10\" onload=\"alert(1)",
                "shapes", JsonValue.arr(JsonValue.obj("name", "x", "svg", "<svg viewBox=\"0 0 10 10\"><rect width=\"5\" height=\"5\" onclick=\"alert(1)\"/><script>alert(2)</script></svg>"))))).toString());
        JsonValue pk;
        try {
            pk = Api.get("/api/drawing-desk/packs");
        } finally {
            Steps.unlink(pack);
        }
        JsonValue mine = pk.get("packs").find(p -> p.str("file").equals("zz-rv32.json"));
        JsonValue cat = mine.get("categories").get(0);
        JsonValue problems = pk.get("problems");
        check(cat.str("viewBox").isEmpty() && problems.any(x -> x.str().contains("viewBox")), cat, problems);
        for (JsonValue s : cat.get("shapes"))
            check(!s.str("svg").contains("onclick") && !s.str("svg").contains("<script"), s);
        check(pk.get("packs").any(p -> p.str("file").equals("characters.json")) && problems.filter(x -> !x.str().contains("zz-rv32")).isEmpty(), problems);   // the shipped packs are unaffected
        // outside APIs: a number that isn't one is left out, never passed on as text
        JsonValue lt, ov;
        Mock.flag("bad_numbers", true);
        try {
            lt = Api.get("/api/lottie/search?q=tiger").get("results");
            ov = Api.get("/api/openverse/images/search?q=planet").get("results");
        } finally {
            Mock.flag("bad_numbers", false);
        }
        check(lt.truthy() && lt.all(x -> x.get("downloads").isNull()), lt.map(x -> x.opt("downloads")));
        check(ov.truthy() && ov.get(0).get("width").isNull() && ov.get(0).get("height").is(1920), ov);
        // a 3D character's spec: numbers and colours only where the builder puts them into the page (last: it needs numpy)
        Path glb = Media.testGlb(ctx);
        if (glb == null) return;
        JsonValue up = Api.okRaw("/api/3d-player/upload?name=RV32%20man", glb);
        JsonValue im = ok("/api/3d-player/models", JsonValue.obj("name", "RV32 man", "file", up.str("file"), "poster", Steps.POSTER));
        JsonValue good = JsonValue.obj("name", "Hero", "sliders", JsonValue.obj("height", 0.5), "colors", JsonValue.obj("skin", "#a07050"), "pieces", JsonValue.arr(JsonValue.obj("piece", "shirt_01", "color", "#112233")),
                "hair", "short02", "clothes", JsonValue.arr("shirt_01"), "tints", JsonValue.obj("hair", "#000000"), "outfit", "casual", "outfit_colors", JsonValue.obj("top", "#ffffff"));
        ok("/api/3d-characters/spec", JsonValue.obj("id", im.str("id"), "spec", good));   // an older spec's own keys (outfit…) still save
        for (JsonValue bad : List.of(JsonValue.obj("sliders", JsonValue.obj("height", "0.5\"><img src=x onerror=alert(1)>")), JsonValue.obj("colors", JsonValue.obj("skin", "red;background:url(x)")),
                JsonValue.obj("pieces", JsonValue.arr(JsonValue.obj("piece", "a", "color", "<b>"))), JsonValue.obj("name", "<img src=x onerror=alert(1)>"), JsonValue.obj("hair", "x\" onmouseover=\"alert(1)"))) {
            JsonValue spec = good.copy();
            for (String k : bad.keys()) spec.put(k, bad.get(k));
            Http.Res d = Http.call("POST", "/api/3d-characters/spec", JsonValue.obj("id", im.str("id"), "spec", spec));
            eq(d.status(), 400, bad, d);
        }
        String page = Text.read(TestEnvironment.ROOT.resolve("user-additional-features/3d player/user-accessible-features/3d characters/page/3d-characters.js"));
        check(page.contains("value=\"${esc(val(k, d))}\""));   // and the page escapes the slider value it writes
        Api.delete("/api/images/" + im.str("id"));
    }
}
