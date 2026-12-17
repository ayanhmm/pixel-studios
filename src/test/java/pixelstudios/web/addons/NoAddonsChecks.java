package pixelstudios.web.addons;

import addontests.openapis.OpenApiAloneChecks;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Part of the addons group: a studio without any add-on (their folder absent): the same build, another add-ons folder. */
final class NoAddonsChecks {
    private NoAddonsChecks() {}

    static void withoutAddons(TestContext ctx) {
        int port = SideStudio.quietPort();
        Path data = ctx.tmp().resolve("noaddons-data"), empty = Support.mkdirs(ctx.tmp().resolve("no-addons"));
        try (SideStudio s = SideStudio.start(TestEnvironment.classes(), SideStudio.env(ctx, data, port, empty), ctx.tmp().resolve("noaddons-server.log"), port, "no-add-ons server start")) {
            checkIt(s, data);
        }
    }

    private static boolean noAutopilot(Api.Other a) {
        if (a.status() != 404) return false;
        String error = SideStudio.json(a).str("error");
        return error.startsWith("Agent autopilot cannot connect.") && error.endsWith("Ask the administrator.");
    }

    private static void checkIt(SideStudio s, Path data) {
        JsonValue s2 = s.state();
        eq(s2.get("addons"), JsonValue.arr(), s2.get("addons"));
        Api.Other a = s.call("POST", "/api/voice-studio/render", JsonValue.obj("pieces", JsonValue.arr()));
        check(a.status() == 404 && SideStudio.json(a).str("error").contains("isn't installed"), a);
        String[][] gone = {{"GET", "/api/commons/search?q=moon"}, {"GET", "/api/openverse/search?q=flute"}, {"GET", "/api/lottie/search?q=cat"}, {"POST", "/api/videos/commons"}};
        for (String[] g : gone) {
            a = s.call(g[0], g[1], g[0].equals("POST") ? JsonValue.obj() : null);
            check(a.status() == 404, g[1], a);
        }
        check(s2.get("generators").filter(g -> g.str("kind").equals("search")).isEmpty(), s2.get("generators"));
        Set<String> left = Support.set(s2.get("sites"), "id");
        left.retainAll(OpenApiAloneChecks.OPEN_API_SITES);
        check(left.isEmpty(), "a removed open API keeps its Connections card");
        Path anim = data.resolve("media/images/lottie");   // a saved animation is still served without its open API
        Text.write(anim.resolve("kept.json"), "{}");
        check(Http.send("http://127.0.0.1:" + s.port + "/user-data/media/images/lottie/kept.json", "GET", null, java.util.Map.of(), 30).status() == 200);
        for (String path : List.of("/api/agent-scripts", "/api/agent-scripts/refresh")) {
            a = s.call("POST", path, JsonValue.obj("title", "x"));
            check(noAutopilot(a), path, a);
        }
        check(!s2.get("config").has("agent_scripts"), s2.get("config"));
        // (2026-12-13) without semantic search: the Catalog search answers by words and says why; its tab's routes say who to ask
        JsonValue byWords = SideStudio.json(s.call("GET", "/api/catalog/search?q=moon&by=meaning", null));
        check(byWords.is("by", "words") && byWords.is("meaning", "missing") && byWords.str("note").contains("Ask the administrator"), byWords);
        for (String[] g : new String[][] {{"GET", "/api/semantic-index"}, {"POST", "/api/semantic-index/rebuild"}}) {
            a = s.call(g[0], g[1], g[0].equals("POST") ? JsonValue.obj() : null);
            check(a.status() == 404 && SideStudio.json(a).str("error").startsWith("Search by meaning cannot connect."), g[1], a);
        }
        check(!s2.get("config").has("semantic-search"), s2.get("config"));
        for (String path : List.of("/api/docs/agents", "/api/agent-scripts")) {
            a = s.call("GET", path, null);
            check(noAutopilot(a), a);
        }
        for (String path : List.of("/api/instructions/samples", "/api/styles/samples")) {
            a = s.call("GET", path, null);
            check(a.status() == 200 && SideStudio.json(a).get("samples").is(JsonValue.arr()), path, a);
        }
        // locally hosted models (2026-12-13): their routes say who to ask; nothing is listed, and Connections keeps no local site
        String noModels = "Locally hosted models cannot connect. Ask the administrator.";
        for (String[] g : new String[][] {{"POST", "/api/local-models"}, {"POST", "/api/local-models/read-folder"}, {"POST", "/api/local-models/x/start"}, {"GET", "/api/local-models/x/log"}}) {
            a = s.call(g[0], g[1], g[0].equals("POST") ? JsonValue.obj("name", "x", "role", "voice") : null);
            check(a.status() == 404 && SideStudio.json(a).str("error").equals(noModels), g[1], a);
        }
        check(s2.get("local_models").is(JsonValue.arr()), s2.get("local_models"));
        check(s2.get("sites").filter(x -> x.truthy("local")).isEmpty(), "a local model listed without its add-on");
        JsonValue pr = SideStudio.json(s.call("POST", "/api/projects", JsonValue.obj("name", "No add-ons", "topic", "t", "site", "kling", "format", "vertical")));
        // (2026-12-13) a scene made on this Mac says who to ask; one made on an online site still says so; Generate from a picture model on this Mac too
        JsonValue rr = SideStudio.json(s.call("POST", "/api/reels", JsonValue.obj("project_id", pr.str("id"), "title", "No models", "prompts", JsonValue.arr(JsonValue.obj("visual", "a sea", "maker", "render"), JsonValue.obj("visual", "a hill")))));
        String render = "/api/reels/" + rr.str("id") + "/clips/";
        a = s.call("POST", render + rr.get("clips").get(0).str("id") + "/render", JsonValue.obj("html", "<div></div>", "duration", 2));
        check(a.status() == 404 && SideStudio.json(a).str("error").equals(noModels), a);
        a = s.call("POST", render + rr.get("clips").get(1).str("id") + "/render", JsonValue.obj("html", "<div></div>", "duration", 2));
        check(a.status() == 400 && SideStudio.json(a).str("error").contains("online site"), a);
        String c0 = render + rr.get("clips").get(0).str("id");
        check(s.call("POST", c0, JsonValue.obj("narration", "One two.")).status() == 200);
        a = s.call("POST", c0 + "/voice", JsonValue.obj());   // a scene's voice is spoken by a model on this Mac
        check(a.status() == 404 && SideStudio.json(a).str("error").equals(noModels), a);
        String imgs = "/api/reels/" + rr.str("id") + "/images";
        JsonValue card = SideStudio.json(s.call("POST", imgs, JsonValue.obj("kind", "place", "name", "The moon", "notes", "")));
        a = s.call("POST", imgs, JsonValue.obj("id", card.str("id"), "gen", JsonValue.obj("prompt", "moon", "via", "lm-gone")));
        check(a.status() == 400 && SideStudio.json(a).str("error").contains(noModels), a);
        a = s.call("POST", "/api/projects", JsonValue.obj("id", pr.str("id"), "voices", JsonValue.arr(JsonValue.obj("name", "Deep", "effects", JsonValue.obj("voice", JsonValue.obj("pitch", 40))))));
        check(a.status() == 400 && SideStudio.json(a).str("error").contains("pitch"), a);   // still checked
        a = s.call("POST", "/api/projects", JsonValue.obj("id", pr.str("id"), "voices", JsonValue.arr(JsonValue.obj("name", "Deep", "effects", JsonValue.obj("voice", JsonValue.obj("pitch", -3, "echo", "room"))))));
        check(a.status() == 200 && a.json().get("voices").get(0).get("effects").is(JsonValue.obj("voice", JsonValue.obj("pitch", -3, "echo", "room"))), a);   // kept
    }
}
