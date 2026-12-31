package pixelstudios.web.basics;

import pixelstudios.web.addons.SideStudio;
import pixelstudios.web.basics.layout.HelpTexts;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Programs;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Test group help_texts (2026-12-31): the "?" words come from help-text files. /help-texts.js hands the page every text
 * before it draws (the studio's area files and each turned-on add-on's own file); an add-on's texts arrive and leave with
 * it; the proofreading script (src/main/tools/help-proof) writes every text, add-ons' included, into one page. The page
 * side (the "?" box, More, ⌘K Help) is in the page checks, frontend/selftest/help-texts.js.
 */
final class HelpTextsTests {
    private HelpTextsTests() {}

    private static final String ADD_ONS = "user-additional-features/";

    static void helpTexts(TestContext ctx) {
        // the files, as the studio reads them
        Map<String, Set<String>> wanted = new TreeMap<>();   // file → its ids
        for (HelpTexts.HelpFile f : HelpTexts.files(TestEnvironment.ROOT)) wanted.put(f.shown(), new TreeSet<>(f.texts().keys()));
        check(wanted.keySet().stream().filter(f -> f.startsWith("static/help-texts/")).count() >= 8, "the studio's area files weren't found", wanted.keySet());

        // the page gets them all in one script, before the first draw: no request for each "?"
        Http.Res js = Http.call("GET", "/help-texts.js");
        eq(js.status(), 200, js);
        check(js.header("Content-Type").startsWith("text/javascript"), "/help-texts.js is a script", js.header("Content-Type"));
        Map<String, JsonValue> sent = files(js.text());
        Set<String> on = new TreeSet<>(state().get("addons").strs("id"));
        wanted.forEach((file, ids) -> {
            boolean core = file.startsWith("static/help-texts/");
            String area = core ? file.substring("static/help-texts/".length(), file.length() - 5) : null;
            JsonValue got = sent.get(core ? file : file.substring(ADD_ONS.length()));   // an add-on's file is named from the add-ons' folder
            if (!core && got == null) return;   // an add-on turned off for the tests
            check(got != null, file + " isn't sent to the page", sent.keySet());
            check(!got.has("error"), file + " came with an error", got);
            eq(new TreeSet<>(got.get("texts").keys()), ids, file + ": every text arrives as it is in the file");
            if (core) eq(got.str("area"), area, file);
            else check(on.contains(got.str("area")), file + " is sent, but its add-on isn't on", got.str("area"));
        });
        for (String id : on) {
            long theirs = sent.values().stream().filter(f -> f.has("addon") && f.str("area").equals(id)).count();
            check(theirs <= 1, "an add-on sends one file of texts", id);
        }
        check(sent.containsKey("drawing desk/help-texts.json"), "the drawing desk's texts arrive with it", sent.keySet());

        // …and leave with it: a studio with the drawing desk turned off sends none of its texts (its "?" shows core's short text)
        int port = SideStudio.quietPort();
        Path data = ctx.tmp().resolve("help-texts-data");
        Text.write(data.resolve("configs").resolve("server").resolve("server.json"),
                "{\"host\": \"pixelstudios.localhost\", \"addons\": {\"deny\": [\"drawing-desk\"]}}");
        try (SideStudio s = SideStudio.start(TestEnvironment.classes(), SideStudio.env(ctx, data, port, TestEnvironment.ROOT.resolve("user-additional-features")),
                ctx.tmp().resolve("help-texts-server.log"), port, "studio without the drawing desk")) {
            Http.Res res = Http.send("http://127.0.0.1:" + port + "/help-texts.js", "GET", null, Map.of(), 30);
            eq(res.status(), 200, res);
            Map<String, JsonValue> without = files(res.text());
            check(!without.containsKey("drawing desk/help-texts.json"), "a turned-off add-on's texts don't arrive", without.keySet());
            check(without.values().stream().noneMatch(f -> f.has("texts") && f.get("texts").keys().stream().anyMatch(k -> k.startsWith("drawing-desk."))), "no drawing-desk text anywhere");
            check(without.containsKey("static/help-texts/clips-editor.json"), "the studio's own texts stay");
        }

        // the proofreading script: every text of every file, add-ons' too, on one page, with its id and file
        Path page = ctx.tmp().resolve("help-proof.html");
        String java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        Programs.Out out = Programs.run(Programs.builder(java, "src/main/tools/help-proof/HelpProof.java", TestEnvironment.ROOT, page), 300);
        eq(out.code(), 0, out.all());
        String html = Text.read(page);
        int n = 0;
        for (Map.Entry<String, Set<String>> f : wanted.entrySet()) {
            check(html.contains(f.getKey()), "the proofreading page names " + f.getKey());
            for (String id : f.getValue()) { check(html.contains(">" + id + " · " + f.getKey() + "<"), "the proofreading page has " + id); n++; }
        }
        check(out.stdout().contains("Wrote " + n + " help texts"), "it says how many it wrote", out.stdout());
        check(!html.contains("class=\"problem\""), "the proofreading page lists no problems", out.stdout());
    }

    /** window.HELP_FILES = [...] → file → what was sent for it. */
    private static Map<String, JsonValue> files(String script) {
        int a = script.indexOf("window.HELP_FILES = "), b = script.lastIndexOf(';');
        check(a >= 0 && b > a, "the script sets window.HELP_FILES", script.length() > 200 ? script.substring(0, 200) : script);
        Map<String, JsonValue> out = new TreeMap<>();
        for (JsonValue f : JsonValue.parse(script.substring(a + "window.HELP_FILES = ".length(), b))) out.put(f.str("file"), f);
        return out;
    }
}
