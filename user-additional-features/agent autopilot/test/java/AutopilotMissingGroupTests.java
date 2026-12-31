package addontests.autopilot;

import pixelstudios.web.addons.SideStudio;
import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
import testsupport.helpers.TempDirs;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;

/** Test group: autopilot_missing_group. */
final class AutopilotMissingGroupTests {
    private AutopilotMissingGroupTests() {}

    /**
     * (2026-12-09) Auto-pilot's tool groups are folders (user-accessible-functionalities/…). With one removed (deleting; and, since
     * 2026-12-24, the MCP server folder too),
     * the studio still starts with no add-on problem, that group shows not installed, none of its tools are offered, and a
     * chat that asks for it is told plainly it isn't installed (and a call to one of its tools that there's no such tool).
     */
    static void autopilotMissingGroup(TestContext ctx) {
        if (!Api.addonThere("agent-autopilot")) return;
        FakeLlm.start();
        Path base = ctx.tmp().resolve("autopilot-no-deleting");
        Path addons = base.resolve("addons"), app = base.resolve("app"), data = base.resolve("data");
        Support.copyTree(TestEnvironment.ROOT.resolve("user-additional-features").resolve("agent autopilot"), addons.resolve("agent autopilot"), p -> {
            String n = p.getFileName().toString();
            return n.equals("user-data") || ((n.equals("deleting") || n.equals("mcp server")) && p.getParent().toString().endsWith("user-accessible-functionalities"));
        });
        check(!Files.exists(addons.resolve("agent autopilot/user-accessible-functionalities/deleting")));
        Support.mkdirs(data);
        int port = SideStudio.quietPort();   // (2026-12-09) not a fixed 8782: two test runs at once (two sessions) each get their own
        Map<String, String> env = SideStudio.env(ctx, data, port, addons);
        env.put("PIXEL_STUDIOS_AUTOPILOT_REMOTE_PORTS", String.valueOf(TestEnvironment.AP_REMOTE));
        SideStudio.build(app, env);
        Path log = base.resolve("server.log");
        try (SideStudio s = SideStudio.start(app.resolve("build/classes").toString(), env, log, port, "studio without the deleting group")) {
            checkIt(s, log);
        }
        TempDirs.remove(app);
    }

    /** A call to that studio that must succeed (POST when there is a body). */
    private static JsonValue get(SideStudio s, String path, JsonValue body) {
        Api.Other a = s.call(body != null ? "POST" : "GET", path, body);
        check(a.status() == 200, path, a.status(), a.text());
        return a.json();
    }

    /**
     * (2026-12-16, the owner: "if some addons are absent for a user, the auto pilot will be able to handle those scenarios for all
     * addons right?") This studio has only the agent autopilot add-on: groups that work only through another add-on show not
     * installed and name it; groups that work partly through one keep their own tools and drop the ones that need it.
     */
    private static void addOnsMissing(Map<String, JsonValue> groups, List<String> tools) {
        for (String g : List.of("film", "watermarks", "characters3d", "props3d", "blocky", "look3d", "localmodels", "packs", "testing"))
            check(groups.get(g).get("installed").isFalse() && groups.get(g).str("needs").endsWith(" add-on"), g, groups.get(g));
        check(groups.get("props3d").str("needs").equals("the Prop maker, Sculta prop maker, Movement maker, World maker or 3D scene maker add-on"), groups.get("props3d"));
        check(groups.get("reading").str("needs").isEmpty() && groups.get("voices").get("installed").isTrue() && groups.get("drawing").get("installed").isTrue(), groups.get("voices"));
        check(tools.contains("make_scene_voice") && !tools.contains("voice_presets") && !tools.contains("voice_studio_save"), "voice studio's tools leave");
        check(!tools.contains("drawing_shapes") && !tools.contains("compose_from_shapes") && !tools.contains("search_open_pictures")
                && !tools.contains("search_commons") && !tools.contains("search_open_sounds") && !tools.contains("save_watermark")
                && !tools.contains("make_cover") && !tools.contains("make_3d_scene") && !tools.contains("list_studio_packs")
                && !tools.contains("find_beats") && !tools.contains("cut_to_beats"), "other add-ons' tools leave");   // (2026-12-30) the Audio bridge's too
        check(tools.contains("search_studio") && tools.contains("search_catalog"), "reading stays whole");
    }

    private static void checkIt(SideStudio studio, Path log) {
        check(studio.process.isAlive(), studio.process.isAlive() ? "" : Support.tail(Support.lenient(log), 2000));
        JsonValue s = get(studio, "/api/state", null);
        List<JsonValue> mine = s.has("addons") ? s.get("addons").filter(a -> a.has("folder") && a.str("folder").startsWith("agent autopilot")) : List.of();
        check(!mine.isEmpty() && mine.stream().noneMatch(a -> a.truthy("problem")), mine);
        check(mine.stream().noneMatch(a -> a.str("folder").contains("deleting")), mine);
        // (2026-12-24) the MCP server folder is gone too: Auto-pilot starts without it, and its routes aren't there (the panel says it isn't installed)
        check(mine.stream().noneMatch(a -> a.str("folder").contains("mcp server")) && studio.call("GET", "/api/autopilot-mcp", null).status() == 404, "no MCP server");
        JsonValue ap = get(studio, "/api/autopilot", null);
        Map<String, JsonValue> groups = Support.by(ap.get("groups"), "id");
        check(groups.get("deleting").get("installed").isFalse() && groups.get("reading").get("installed").isTrue(), groups.get("deleting"));
        check(!ap.get("tools").any(t -> t.str("group").equals("deleting")) && !ap.get("tools").strs("name").contains("delete_video"));
        addOnsMissing(groups, ap.get("tools").strs("name"));
        get(studio, AutopilotChats.SETTINGS, JsonValue.obj("hidden_page", false));
        JsonValue loc = get(studio, "/api/autopilot/providers", JsonValue.obj("name", "Here", "style", "openai", "url", "http://127.0.0.1:" + TestEnvironment.AP_LOCAL + "/v1",
                "models", JsonValue.arr(JsonValue.obj("id", "fake-small")))).get("provider");
        JsonValue small = JsonValue.arr(loc.str("id") + "/fake-small");
        get(studio, AutopilotChats.SETTINGS, JsonValue.obj("jobs", JsonValue.obj("talking", small, "writing", small)));
        AutopilotChats.local(AutopilotChats.use("load_tools", JsonValue.obj("groups", JsonValue.arr("deleting", "watermarks"))),
                AutopilotChats.use("delete_video", JsonValue.obj("video_id", "r-nope")), AutopilotChats.say("Deleting isn't installed here."));
        String cid = get(studio, AutopilotChats.CHATS, JsonValue.obj("text", "Delete my old video")).str("id");
        JsonValue c = AutopilotChats.until(() -> get(studio, AutopilotChats.CHATS + "/" + cid, null), "chat without deleting");
        check(c.str("state").equals("done"), c.str("state"), c.opt("status"));
        List<JsonValue> steps = c.get("log").filter(x -> x.opt("kind").is("step"));
        JsonValue lt = JsonValue.of(steps).find(x -> x.str("tool").equals("load_tools"));
        check(!lt.truthy("ok") && lt.str("detail").contains("not installed") && lt.str("detail").contains("Deleting"), lt.str("detail"));
        check(lt.str("detail").contains("needs the Watermarks add-on") && lt.str("detail").contains("contact the app administrator"), lt.str("detail"));
        JsonValue dv = JsonValue.of(steps).find(x -> x.str("tool").equals("delete_video"));
        check(!dv.truthy("ok") && dv.str("detail").contains("no tool delete_video"), dv.str("detail"));
        JsonValue first = AutopilotChats.body(0);
        String offered = (first.has("tools") ? first.get("tools") : JsonValue.arr()).toString();
        check(!offered.contains("\"delete_video\"") && !first.toString().contains("- deleting"), "a missing group isn't offered, not even under More tools");
        String text = Support.lenient(log);
        check(!text.contains("Exception") && !text.contains("SEVERE"), Support.tail(text, 2000));
    }
}
