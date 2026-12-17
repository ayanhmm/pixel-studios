package pixelstudios.web.addons;

import pixelstudios.config.AddOnFolders;
import pixelstudios.config.AddOnSwitches;
import pixelstudios.config.ConfigException;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Part of the addons group (2026-12-16, owner): per-install add-on on/off, server.json {@code "addons": {"allow": [],
 * "deny": []}} and PIXEL_STUDIOS_ADDONS_ALLOW / _DENY. A turned-off add-on is as if its folder were missing, at every
 * level: an outer one, one held inside it, one held inside that.
 */
final class AddonSwitchChecks {
    private AddonSwitchChecks() {}

    static void switches(TestContext ctx) {
        levels(ctx.tmp().resolve("switch-addons"));
        environment();
        wholeStudio(ctx);
    }

    /** A folder tree of three levels: alpha; beta, which holds beta-inner, which holds beta-deep. */
    private static void levels(Path dir) {
        addOn(dir.resolve("alpha"), "alpha", null);
        Path beta = dir.resolve("beta");
        addOn(beta, "beta", "user-accessible-features");
        Path inner = beta.resolve("user-accessible-features").resolve("inner one");
        addOn(inner, "beta-inner", "user-accessible-functionalities");
        addOn(inner.resolve("user-accessible-functionalities").resolve("deep one"), "beta-deep", null);
        Text.write(dir.resolve("stray").resolve("server").resolve("x.txt"), "no addon.json: not an add-on");

        same(ids(dir, List.of(), List.of()), Set.of("alpha", "beta", "beta-inner", "beta-deep"), "nothing set: every add-on is on");
        // deny, at each level
        same(ids(dir, List.of(), List.of("alpha")), Set.of("beta", "beta-inner", "beta-deep"), "an outer add-on turned off");
        same(ids(dir, List.of(), List.of("beta")), Set.of("alpha"), "a turned-off parent takes everything inside it");
        same(ids(dir, List.of(), List.of("beta-inner")), Set.of("alpha", "beta"), "a held add-on turned off, with the one inside it");
        same(ids(dir, List.of(), List.of("beta-deep")), Set.of("alpha", "beta", "beta-inner"), "the deepest add-on turned off alone");
        same(ids(dir, List.of(), List.of("beta-*")), Set.of("alpha", "beta"), "a pattern");
        same(ids(dir, List.of(), List.of("*")), Set.of(), "deny * turns every add-on off");
        // allow: the whole chain must be allowed
        same(ids(dir, List.of("beta-deep"), List.of()), Set.of(), "allowing an inner one alone isn't enough");
        same(ids(dir, List.of("beta", "beta-deep"), List.of()), Set.of("beta"), "the chain is broken at beta-inner");
        same(ids(dir, List.of("beta", "beta-inner", "beta-deep"), List.of()), Set.of("beta", "beta-inner", "beta-deep"), "the whole chain allowed");
        same(ids(dir, List.of("beta*"), List.of()), Set.of("beta", "beta-inner", "beta-deep"), "a pattern allows the chain");
        same(ids(dir, List.of("alpha"), List.of()), Set.of("alpha"), "only alpha allowed");
        // deny wins over allow
        same(ids(dir, List.of("*"), List.of("beta-inner")), Set.of("alpha", "beta"), "deny wins over allow");
    }

    /** The environment's lists replace server.json's; a bad entry is refused. */
    private static void environment() {
        AddOnSwitches file = new AddOnSwitches(List.of("alpha"), List.of("beta"));
        AddOnSwitches env = file.withEnv(Map.of("PIXEL_STUDIOS_ADDONS_DENY", " Voice-Studio , publishing-* ,"));
        eq(env.deny(), List.of("voice-studio", "publishing-*"), env.deny());
        eq(env.allow(), List.of("alpha"), "the allow list the environment doesn't set stays");
        check(env.on(List.of("publishing")) == false, "allow [alpha] keeps publishing off");
        AddOnSwitches allowAll = file.withEnv(Map.of("PIXEL_STUDIOS_ADDONS_ALLOW", "*"));
        check(allowAll.on(List.of("alpha")) && !allowAll.on(List.of("beta")) && allowAll.on(List.of("publishing", "publishing-instagram")), "allow * with deny beta");
        check(file.withEnv(Map.of()) == file, "no environment: the same lists");
        check(new AddOnSwitches(List.of(), List.of("publishing-instagram")).on(List.of("publishing")), "a nested id doesn't turn off its parent");
        check(!new AddOnSwitches(List.of(), List.of("publishing-instagram")).on(List.of("publishing", "publishing-instagram")), "a nested add-on by its own id");
        check(!new AddOnSwitches(List.of(), List.of("agent-autopilot")).on(List.of("agent-autopilot", "autopilot-deleting")), "a turned-off parent turns off its tool group");
        boolean refused = false;
        try { file.withEnv(Map.of("PIXEL_STUDIOS_ADDONS_ALLOW", "ok,../etc")); } catch (ConfigException e) { refused = e.getMessage().contains("PIXEL_STUDIOS_ADDONS_ALLOW"); }
        check(refused, "a bad entry in the environment is refused");
        check(AddOnSwitches.error("voice studio") != null && AddOnSwitches.error("voice-studio") == null && AddOnSwitches.error("*") == null, "entry checks");
    }

    /** A studio whose user-data/configs/server/server.json turns two add-ons off: it starts, and they're as if missing. */
    private static void wholeStudio(TestContext ctx) {
        int port = SideStudio.quietPort();
        Path data = ctx.tmp().resolve("switch-data");
        Text.write(data.resolve("configs").resolve("server").resolve("server.json"),
                "{\"host\": \"pixelstudios.localhost\", \"addons\": {\"deny\": [\"drawing-desk\", \"publishing-*\"]}}");
        try (SideStudio s = SideStudio.start(TestEnvironment.classes(), SideStudio.env(ctx, data, port, TestEnvironment.ROOT.resolve("user-additional-features")),
                ctx.tmp().resolve("switch-server.log"), port, "studio with add-ons turned off")) {
            JsonValue all = s.state().get("addons");
            Set<String> ids = Support.set(all, "id");
            check(!ids.contains("drawing-desk"), "drawing-desk is turned off", ids);
            check(ids.contains("publishing") && ids.stream().noneMatch(i -> i.startsWith("publishing-")), "publishing stays, its platforms are off", ids);
            check(ids.contains("voice-studio"), "an add-on not named stays on", ids);
            check(Http.send("http://127.0.0.1:" + port + "/addons/drawing-desk/page/character-builder/parts.js", "GET", null, Map.of(), 30).status() == 404, "a turned-off add-on's page files aren't served");
        }
    }

    private static void addOn(Path folder, String id, String holds) {
        Text.write(folder.resolve("addon.json"), "{\"id\": \"" + id + "\", \"name\": \"" + id + "\"" + (holds == null ? "" : ", \"holds\": \"" + holds + "\"") + "}");
    }

    /** The add-ons on, whatever order the expected set was written in. */
    private static void same(Set<String> actual, Set<String> expected, String why) {
        check(actual.equals(expected), why, "expected " + new java.util.TreeSet<>(expected) + " but got " + actual);
    }

    private static Set<String> ids(Path dir, List<String> allow, List<String> deny) {
        Set<String> out = new java.util.TreeSet<>();
        for (Path f : AddOnFolders.folders(dir, new AddOnSwitches(allow, deny)))
            out.add(JsonValue.parse(Text.read(f.resolve("addon.json"))).str("id"));
        return out;
    }
}
