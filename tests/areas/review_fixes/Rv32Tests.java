package areas.review_fixes;

import helpers.Api;
import helpers.Ctx;
import helpers.Env;
import helpers.Http;
import helpers.J;
import helpers.Media;
import helpers.Text;
import helpers.standins.Mock;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static helpers.Api.ok;
import static helpers.Check.check;
import static helpers.Check.eq;

/** Test groups: rv32, rv44. */
final class Rv32Tests {
    private Rv32Tests() {}

    /** A one-pixel picture, as a model's poster. */
    static final String POSTER = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg==";

    /**
     * Code review 2026-12-08 #32: no markup from a shared drawing-desk pack, a 3D character's spec or an outside
     * API's numbers reaches the page.
     */
    static void rv32(Ctx ctx) {
        // a drawing desk pack with a handler in a shape and markup in its viewBox
        Path pack = Env.ROOT.resolve("user-additional-features").resolve("drawing desk").resolve("user-readymade-shapes").resolve("zz-rv32.json");
        Text.write(pack, J.obj("name", "RV32", "for", J.arr("character"), "categories", J.arr(J.obj("name", "Bad", "viewBox", "0 0 10 10\" onload=\"alert(1)",
                "shapes", J.arr(J.obj("name", "x", "svg", "<svg viewBox=\"0 0 10 10\"><rect width=\"5\" height=\"5\" onclick=\"alert(1)\"/><script>alert(2)</script></svg>"))))).toString());
        J pk;
        try {
            pk = Api.get("/api/drawing-desk/packs");
        } finally {
            Shared.unlink(pack);
        }
        J mine = pk.get("packs").find(p -> p.str("file").equals("zz-rv32.json"));
        J cat = mine.get("categories").get(0);
        J problems = pk.get("problems");
        check(cat.str("viewBox").isEmpty() && problems.any(x -> x.str().contains("viewBox")), cat, problems);
        for (J s : cat.get("shapes"))
            check(!s.str("svg").contains("onclick") && !s.str("svg").contains("<script"), s);
        check(pk.get("packs").any(p -> p.str("file").equals("characters.json")) && problems.filter(x -> !x.str().contains("zz-rv32")).isEmpty(), problems);   // the shipped packs are unaffected
        // outside APIs: a number that isn't one is left out, never passed on as text
        J lt, ov;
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
        J up = Api.okRaw("/api/3d-player/upload?name=RV32%20man", glb);
        J im = ok("/api/3d-player/models", J.obj("name", "RV32 man", "file", up.str("file"), "poster", POSTER));
        J good = J.obj("name", "Hero", "sliders", J.obj("height", 0.5), "colors", J.obj("skin", "#a07050"), "pieces", J.arr(J.obj("piece", "shirt_01", "color", "#112233")),
                "hair", "short02", "clothes", J.arr("shirt_01"), "tints", J.obj("hair", "#000000"), "outfit", "casual", "outfit_colors", J.obj("top", "#ffffff"));
        ok("/api/3d-characters/spec", J.obj("id", im.str("id"), "spec", good));   // an older spec's own keys (outfit…) still save
        for (J bad : List.of(J.obj("sliders", J.obj("height", "0.5\"><img src=x onerror=alert(1)>")), J.obj("colors", J.obj("skin", "red;background:url(x)")),
                J.obj("pieces", J.arr(J.obj("piece", "a", "color", "<b>"))), J.obj("name", "<img src=x onerror=alert(1)>"), J.obj("hair", "x\" onmouseover=\"alert(1)"))) {
            J spec = good.copy();
            for (String k : bad.keys()) spec.put(k, bad.get(k));
            Http.Res d = Http.call("POST", "/api/3d-characters/spec", J.obj("id", im.str("id"), "spec", spec));
            eq(d.status(), 400, bad, d);
        }
        String page = Text.read(Env.ROOT.resolve("user-additional-features/3d player/user-accessible-features/3d characters/page/3d-characters.js"));
        check(page.contains("value=\"${esc(val(k, d))}\""));   // and the page escapes the slider value it writes
        Api.delete("/api/images/" + im.str("id"));
    }

    /** A POST with a JSON body that gives up after these seconds. */
    private static Http.Res within(String path, J body, int seconds) throws IOException {
        return Http.trySend(Env.B + path, "POST", body.toString().getBytes(StandardCharsets.UTF_8), Map.of("Content-Type", "application/json"), seconds);
    }

    /**
     * Code review 2026-12-08 #44: many requests waiting their turn on a model (here 18 scorings behind a slow one) don't
     * take every request thread: a small change still answers at once.
     */
    static void rv44(Ctx ctx) {
        Shared.Model stand = Shared.standIn(ctx, "rv44-score", "score");
        J m = stand.m();
        Path pic = Shared.png(ctx.tmp().resolve("rv44.png"), "green", "200x200");
        J im = Shared.under(Shared.upload("/api/images/upload?name=TEST%20rv44", pic, "rv44.png"), "image");
        Path slow = Text.write(stand.folder().resolve("slow"), "x");
        List<Shared.Background<Http.Res>> waiting = new ArrayList<>();
        Http.Res answered = null;
        String none = null;
        double took;
        try {
            for (int i = 0; i < 18; i++)
                waiting.add(new Shared.Background<>(() -> Http.send(Env.B + "/api/images/" + im.str("id") + "/score", "POST",
                        J.obj("via", m.str("id")).toString().getBytes(StandardCharsets.UTF_8), Map.of("Content-Type", "application/json"), 120)));
            Api.sleep(1.5);
            long t0 = System.currentTimeMillis();
            try {
                answered = within("/api/library", J.obj("kind", "hashtags", "name", "TEST rv44", "text", "#rv44"), 3);
            } catch (IOException e) {   // (no answer within 3 s)
                none = "no answer: " + e;
            }
            took = (System.currentTimeMillis() - t0) / 1000.0;
        } finally {
            Shared.unlink(slow);
        }
        for (var w : waiting) w.join(120);
        check(answered != null && answered.status() == 200 && took < 2.5, answered, none, took);
        Api.delete("/api/library/" + answered.json().str("id"));
        Api.delete("/api/images/" + im.str("id"));
        Api.delete("/api/local-models/" + m.str("id"));
    }
}
