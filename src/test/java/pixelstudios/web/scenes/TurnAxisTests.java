package pixelstudios.web.scenes;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Fixtures;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;

/** Test group: turn_axis. */
final class TurnAxisTests {
    private TurnAxisTests() {}

    private static JsonValue whole(String kind, Object... more) {
        JsonValue s = JsonValue.obj("part", "whole", "kind", kind);
        for (int i = 0; i < more.length; i += 2) s.put((String) more[i], more[i + 1]);
        return s;
    }

    /**
     * A whole character turning about an axis (2026-12-09, owner: "rotate a charater slowly around some axis", then
     * "Coin turn for 2D too"): axis round / forward / sideways on a spin or keys step of the whole or body, once (a spin turns
     * round one time), hold (keys stay at their last key); a drawn movement or picture can't tip forward.
     */
    static void turnAxis(TestContext ctx) {
        JsonValue k2 = JsonValue.arr(JsonValue.obj("at", 0), JsonValue.obj("at", 1, "deg", 90));
        JsonValue good = ok("/api/movements", JsonValue.obj("name", "TEST slow turn", "type", "rigged-2d", "steps", JsonValue.arr(
                whole("keys", "axis", "round", "hold", true, "duration", 6, "keys", k2),
                whole("spin", "axis", "sideways", "once", true))));
        JsonValue steps = good.get("steps");
        check(steps.get(0).str("axis").equals("round") && steps.get(0).get("hold").isTrue() && steps.get(1).get("once").isTrue(), steps);
        JsonValue three = ok("/api/movements", JsonValue.obj("name", "TEST tip 3D", "type", "3d", "steps", JsonValue.arr(
                JsonValue.obj("part", "body", "kind", "keys", "axis", "forward", "keys", JsonValue.arr(JsonValue.obj("at", 0), JsonValue.obj("at", 1, "deg", 20, "twist", 10))),
                JsonValue.obj("part", "body", "kind", "spin", "axis", "round", "once", true, "speed", 0.5))));
        check(three.get("steps").get(0).str("axis").equals("forward"), three.get("steps"));
        Object[][] bads = {{whole("keys", "axis", "upside", "keys", k2), "axis is one of"},
                {JsonValue.obj("part", "head", "kind", "keys", "axis", "round", "keys", k2), "whole character"},
                {whole("swing", "axis", "round"), "spin or keys"},
                {whole("keys", "once", true, "keys", k2), "spin step"},
                {whole("spin", "hold", true), "keys step"},
                {whole("spin", "once", "yes"), "spin step"},
                {whole("keys", "axis", "forward", "keys", k2), "can't tip forward"}};
        for (Object[] bad : bads) {
            Http.Res e = Http.call("POST", "/api/movements", JsonValue.obj("name", "TEST bad turn", "type", "rigged-2d", "steps", JsonValue.arr(bad[0])));
            check(e.status() == 400 && e.error().contains((String) bad[1]), bad[0], e);
        }
        // a drawn picture's own way of a movement: forward refused, round kept
        JsonValue rigged = ok("/api/images/code", JsonValue.obj("name", "TEST turn rigged", "svg", Fixtures.RIGGED, "tags", JsonValue.arr("thing")));
        String image = "/api/images/" + rigged.str("id");
        Http.Res e = Http.call("POST", image, JsonValue.obj("moves", JsonValue.obj("custom", JsonValue.arr(JsonValue.obj("movement", good.str("id"),
                "steps", JsonValue.arr(whole("keys", "axis", "forward", "keys", k2)))))));
        check(e.status() == 400 && e.error().contains("can't tip forward"), e);
        JsonValue d = ok(image, JsonValue.obj("moves", JsonValue.obj("custom", JsonValue.arr(JsonValue.obj("movement", good.str("id"), "steps", JsonValue.arr(whole("spin", "axis", "round", "once", true)))))));
        check(d.get("moves").get("custom").get(0).get("steps").get(0).str("axis").equals("round"), d.opt("moves"));
        // both players and the form know it
        String app = Api.pageSource(), p3 = runtime();
        check(app.contains("function coinFrames(") && app.contains("class=\"mf-axis\"") && app.contains("keyValAt(st.keys, u, \"deg\", st.hold)"), "page");
        check(p3.contains("st.axis === \"sideways\") roll += turnBy") && p3.contains("mover.rotation.z = -roll") && p3.contains("keyAt(st.keys, p, \"deg\", st.hold)"), "3D player");
        Api.delete(image + "?force=1");
        for (JsonValue m : List.of(good, three)) Api.delete("/api/movements/" + m.str("id"));
    }

    /** The 3D player's page code, all of it. */
    private static String runtime() {
        try (Stream<Path> s = Files.list(TestEnvironment.ROOT.resolve("user-additional-features/3d player/page/runtime"))) {
            return s.filter(p -> p.getFileName().toString().endsWith(".js")).sorted().map(Text::read).collect(Collectors.joining());
        } catch (IOException e) {
            throw new AssertionError("no 3D player: " + e);
        }
    }
}
