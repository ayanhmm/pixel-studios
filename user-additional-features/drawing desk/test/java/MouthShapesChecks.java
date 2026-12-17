package addontests.drawingdesk;

import pixelstudios.web.addons.Support;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;

import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Check.check;

/** Part of the addons group: the nine lip-sync mouth shapes (2026-12-16): the "Mouth shapes" ready-made group as the studio serves it, and the geometry's own checks in node. */
public final class MouthShapesChecks {
    private MouthShapesChecks() {}

    private static final Path TESTS = TestEnvironment.ROOT.resolve("user-additional-features/drawing desk/test");

    public static void run() {
        JsonValue pk = Support.get("/api/drawing-desk/packs").json();
        JsonValue cat = Support.by(pk.get("packs"), "file").get("characters.json").get("categories").find(c -> c.str("name").equals("Mouth shapes"));
        check(cat != null && cat.get("shapes").size() == 10, "the Mouth shapes group is in the characters pack");
        String all = cat.get("shapes").get(0).str("svg");
        for (String layer : List.of("mouth-a", "mouth-b", "mouth-c", "mouth-d", "mouth-e", "mouth-f", "mouth-g", "mouth-h", "mouth-x"))
            check(all.contains("data-desk-layer=\"" + layer + "\""), layer);
        JsonValue ix = Support.get("/api/drawing-desk/packs/index?pack=characters").json();
        check(ix.get("categories").find(c -> c.str("name").equals("Mouth shapes")).get("shapes").size() == 10, "and in the pack's index");
        String node = Support.which("node");
        if (node == null) {
            TestEnvironment.skip("the mouth shapes' geometry (no node)");
            return;
        }
        Programs.Out r = Programs.run(Programs.builder(node, TESTS.resolve("frontend/mouth_shapes_test.mjs")), 60);
        check(r.code() == 0, Support.tail(r.all(), 1500));
    }
}
