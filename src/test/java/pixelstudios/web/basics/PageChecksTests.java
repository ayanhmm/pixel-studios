package pixelstudios.web.basics;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Programs;
import testsupport.helpers.TempDirs;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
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
        Path prof = TempDirs.make("pixelstudios-chrome-");
        Programs.Out r;
        try {
            r = Programs.run(Programs.builder(TestEnvironment.CHROME, "--headless=new", "--disable-gpu", "--enable-unsafe-swiftshader", "--no-first-run", "--no-default-browser-check",
                    "--user-data-dir=" + prof, "--virtual-time-budget=40000", "--dump-dom",
                    "http://127.0.0.1:" + TestEnvironment.PORT + "/home?selftest=1" + extra), 180);
        } finally {
            TempDirs.remove(prof);
        }
        Matcher m = Text.search("(?s)<pre id=\"selftest-out\">(.*?)</pre>", r.stdout());
        check(m != null, "no page check results", tail(r.stdout(), 500), tail(r.stderr(), 800));
        JsonValue res = JsonValue.parse(unescape(m.group(1)));
        List<JsonValue> bad = res.filter(x -> !x.get("ok").truthy());
        List<Path> files;
        try (Stream<Path> s = Stream.of(TestEnvironment.ROOT.resolve("src/test/frontend/selftest").toFile().listFiles()).map(java.io.File::toPath)) {
            files = s.filter(p -> p.getFileName().toString().endsWith(".js")).sorted().toList();
        }
        String all = String.join("\n", files.stream().map(Text::read).toList());
        int want = Text.findAll("(?m)^\\s*await check\\(", all).size() + (extra.isEmpty() ? 0 : 1);   // (code review 2026-12-08 #50) every check gave its result (+ the 3D one)
        check(res.size() == want && bad.isEmpty(), bad.isEmpty() ? res.size() + " " + want + " " + res.map(x -> x.opt("name").toString()) : bad);
    }

    private static String tail(String s, int n) { return s.length() > n ? s.substring(s.length() - n) : s; }

    /** The characters a dumped page writes as &amp;…; (what Python's html.unescape undoes). */
    private static String unescape(String s) {
        Matcher m = Pattern.compile("&(#x[0-9a-fA-F]+|#[0-9]+|amp|lt|gt|quot|apos|nbsp);").matcher(s);
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String e = m.group(1);
            String c = switch (e) {
                case "amp" -> "&";
                case "lt" -> "<";
                case "gt" -> ">";
                case "quot" -> "\"";
                case "apos" -> "'";
                case "nbsp" -> " ";
                default -> Character.toString(e.startsWith("#x") ? Integer.parseInt(e.substring(2), 16) : Integer.parseInt(e.substring(1)));
            };
            m.appendReplacement(out, Matcher.quoteReplacement(c));
        }
        m.appendTail(out);
        return out.toString();
    }
}
