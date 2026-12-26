package pixelstudios.web.basics;

import testsupport.helpers.ChromePage;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static testsupport.helpers.Check.check;

/** Test groups: page_checks. */
final class PageChecksTests {
    private PageChecksTests() {}

    /**
     * Code review 2026-12-02 #37: the page's own checks (src/test/frontend/selftest/) in headless Chrome against this server:
     * keyboard menu entries, the cast's default places, number limits, names and labels, undo steps, every template
     * drawing a scene, SVG written as XML. Skipped when Google Chrome isn't installed.
     */
    static void pageChecks(TestContext ctx) {
        if (!TestEnvironment.chromeThere()) {
            TestEnvironment.skip("the page checks (Google Chrome isn't installed)");
            return;
        }
        Path glb = Media.testGlb(ctx);   // (code review 2026-12-08 #36) a model for the 3D check: WebGL through SwiftShader
        String extra = "";
        if (glb != null && Api.addonThere("3d-player"))
            extra = "&glb=" + Text.quote(Api.okRaw("/api/3d-player/upload?name=selftest", glb).str("file"));
        else
            TestEnvironment.skip("the page check of a 3D model's graphics (no test model)");
        JsonValue res = JsonValue.parse(ChromePage.textOf("http://127.0.0.1:" + TestEnvironment.PORT + "/home?selftest=1" + extra, "#selftest-out", 180));
        List<JsonValue> bad = res.filter(x -> !x.get("ok").truthy());
        List<Path> files;
        try (Stream<Path> s = Stream.of(TestEnvironment.ROOT.resolve("src/test/frontend/selftest").toFile().listFiles()).map(java.io.File::toPath)) {
            files = s.filter(p -> p.getFileName().toString().endsWith(".js")).sorted().toList();
        }
        String all = String.join("\n", files.stream().map(Text::read).toList());
        int want = Text.findAll("(?m)^\\s*await check\\(", all).size() + (extra.isEmpty() ? 0 : 1);   // (code review 2026-12-08 #50) every check gave its result (+ the 3D one)
        check(res.size() == want && bad.isEmpty(), bad.isEmpty() ? res.size() + " " + want + " " + res.map(x -> x.opt("name").toString()) : bad);
    }
}
