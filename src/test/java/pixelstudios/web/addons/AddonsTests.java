package pixelstudios.web.addons;

import addontests.drawingdesk.DrawingDeskChecks;
import addontests.openapis.OpenApiAloneChecks;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: addons. */
final class AddonsTests {
    private AddonsTests() {}

    /**
     * 2026-12-03 (owner): bigger tools are add-ons in user-additional-features/ (the voice studio). Installed: listed in
     * the state, its page files served (never its server code). Absent: its routes say how to get it, voice cards keep
     * their effects (checked, not applied), and the studio works.
     */
    static void addons(TestContext ctx) {
        JsonValue st = state();
        JsonValue all = st.opt("addons").isNull() ? JsonValue.arr() : st.get("addons");
        Map<String, JsonValue> apis = Support.by(JsonValue.of(all.filter(a -> a.str("folder").equals("open apis") || a.str("folder").startsWith("open apis/"))), "id");
        check(apis.keySet().equals(Set.of("open-apis-search", "wikimedia-commons-api", "wikimedia-commons-pictures", "wikimedia-commons-videos", "openverse-api", "openverse-pictures", "openverse-sounds",
                "nasa-api", "nasa-pictures", "nasa-videos", "lottiefiles-api", "lottiefiles-animations", "huggingface-spaces-api", "huggingface-spaces-scoring", "huggingface-spaces-picture-removal", "huggingface-spaces-video-removal", "renderer-apis", "ambientcg-api", "ambientcg-materials", "cremad-api", "cremad-emotions"))
                && apis.values().stream().noneMatch(a -> a.truthy("problem")), all);
        eq(apis.get("openverse-sounds").str("folder"), "open apis/user-accessible-apis/openverse api/user-accessible-api-functionalities/sounds", apis.get("openverse-sounds").str("folder"));
        for (String bad : List.of("open-apis-search/user-accessible-apis/openverse api/server/Openverse.java", "openverse-api/user-accessible-api-functionalities/sounds/server/OpenverseSounds.java"))
            Support.notServed("/addons/" + Text.quote(bad), "served it");   // (an inner add-on's server code, asked through an outer one)
        Map<String, JsonValue> sites = Support.by(st.get("sites"), "id");
        for (String i : List.of("wikimedia-commons", "wikimedia-commons-videos", "openverse", "openverse-images", "lottiefiles", "nasa-pictures", "nasa-videos")) {
            String icon = sites.get(i).str("icon");
            check(icon.startsWith("/addons/") && Support.status(icon) == 200, i, icon);
        }
        String studios = Support.filesUnder(TestEnvironment.ROOT.resolve("src/main/resources/configs")).stream()
                .filter(f -> f.toString().endsWith(".json")).map(Text::read)
                .map(t -> t.replaceAll("\"headings\"\\s*:\\s*\\[[^\\]]*\\]", ""))   // (2027-01-02) the Guides menu's headings name parts of the guide, not an open API
                .collect(java.util.stream.Collectors.joining("\n"));
        check(studios.contains("\"Kling\"") && List.of("commonsApi", "openverseApi", "lottieApi", "nasaApi", "wikidataApi", "\"Openverse\"", "\"LottieFiles\"").stream().noneMatch(studios::contains), "an open API is back in the studio's configs");
        // (2026-12-10, owner: "make sure all open apis codes are only saved there") no built-in open API is listed outside the add-on
        check(Text.search("\"type\"\\s*:\\s*\"api\"", studios) == null, "an open API's file is back in the studio's configs");
        Map<String, JsonValue> byName = Support.by(st.get("sites"), "name");
        String[][] kinds = {{"Hugging Face Spaces API", "scoring"}, {"RemBG", "background-removal"}, {"MatAnyone", "background-removal"}, {"Shotstack API", "render"}};
        for (String[] k : kinds) check(byName.get(k[0]).str("kind").equals(k[1]) && byName.get(k[0]).str("type").equals("api"), k[0], byName.get(k[0]));
        OpenApiAloneChecks.oneOpenApiAlone(ctx);
        eq(st.get("generators").filter(g -> g.str("kind").equals("search")).stream().map(g -> g.str("id")).toList(),
                List.of("wikimedia-commons", "openverse-images", "lottiefiles", "wikimedia-commons-videos", "nasa-pictures", "nasa-videos"), st.get("generators"));
        JsonValue vs = all.findOrNull(a -> a.str("id").equals("voice-studio"));
        check(vs.truthy() && vs.get("scripts").get(0).str().equals("/addons/voice-studio/page/studio/open.js") && !vs.truthy("problem"), all);
        check(Support.status(vs.get("scripts").get(0).str()) == 200);
        for (String bad : List.of("/addons/voice-studio/server/VoiceStudioAddOn.java", "/addons/voice-studio/../../run.sh", "/addons/nope/page/x.js")) {
            int code = Support.status(bad);
            check(code == 404, bad, code);
        }
        JsonValue dd = all.findOrNull(a -> a.str("id").equals("drawing-desk"));   // the drawing desk: page only
        check(dd.truthy() && dd.get("scripts").get(0).str().equals("/addons/drawing-desk/page/character-builder/parts.js") && !dd.truthy("problem"), all);
        Http.Res first = Support.get(dd.get("scripts").get(0).str());
        check(first.status() == 200 && !Support.get("/").text().contains("desk-parts"));
        DrawingDeskChecks.readyShapes();
        pageNames();
        NoAddonsChecks.withoutAddons(ctx);
        AddonSwitchChecks.switches(ctx);   // (2026-12-16) per-install add-on on/off, at every level
        FeatureFlagChecks.flags(ctx);   // (2026-12-21) Site Settings → Feature flags: the file and the person's switches
    }

    /** The names a script declares at its top level. */
    private static Set<String> top(String script) {
        return new LinkedHashSet<>(Text.findAll("(?mU)^(?:const|let|var|function|async function|class)\\s+([A-Za-z_$][\\w$]*)", script));
    }

    /** An add-on's page script declares nothing the studio's page already does (one page, one global scope). */
    private static void pageNames() {
        Set<String> core = top(Api.pageSource());
        List<Path> pages = Support.filesUnder(TestEnvironment.ROOT.resolve("user-additional-features")).stream()
                .filter(f -> f.getFileName().toString().endsWith(".js") && f.getParent().getFileName().toString().equals("page")).toList();
        List<String> names = pages.stream().map(f -> f.getFileName().toString()).toList();
        check(names.contains("ai-scripts.js"));
        check(names.containsAll(List.of("openverse-sounds.js", "openverse-pictures.js", "lottiefiles-animations.js", "commons-pictures.js", "commons-videos.js", "commons-shared.js")));
        for (Path f : pages) {
            Set<String> both = top(Text.read(f));
            both.retainAll(core);
            check(both.isEmpty(), f.getFileName(), both);
        }
    }
}
