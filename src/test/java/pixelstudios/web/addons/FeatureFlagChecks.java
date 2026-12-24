package pixelstudios.web.addons;

import pixelstudios.config.AddOnFolders;
import pixelstudios.config.AddOnSwitches;
import pixelstudios.config.FeatureFlags;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static testsupport.helpers.Check.check;

/**
 * Part of the addons group (2026-12-21, owner): Site Settings → Feature flags. An add-on marked false in
 * configs/features/feature-flags.json, or switched off by the person (user-data/settings/feature-flags.json), is as if its
 * folder were missing at the next start, at every level; a false one can't be switched on; one the file names that isn't
 * installed is listed as off for good; an add-on the file doesn't name stays on. (2026-12-24) Built-in features (Developer tools)
 * are off unless the file's "features" section says true, a file from before that section keeps them off, and the person can
 * switch one off for themselves when the file allows it.
 */
final class FeatureFlagChecks {
    private FeatureFlagChecks() {}

    static void flags(TestContext ctx) {
        levels(ctx.tmp().resolve("flag-addons"));
        builtIn();
        wholeStudio(ctx);
        builtInStudio(ctx);
    }

    private static void builtIn() {
        FeatureFlags none = new FeatureFlags(Map.of(), Set.of()), yes = new FeatureFlags(Map.of(), Set.of(), Map.of("developer-tools", true));
        check(none.featureLocked("developer-tools") && !none.featureOn("developer-tools"), "a built-in feature the file doesn't name is off for good");
        check(new FeatureFlags(Map.of(), Set.of(), Map.of("developer-tools", false)).featureLocked("developer-tools"), "marked false: off for good");
        check(yes.featureOn("developer-tools") && !yes.withUser("developer-tools", false).featureOn("developer-tools"), "marked true: on, and the person can switch it off");
        check(yes.withUser("alpha", false).featureOn("developer-tools"), "an add-on's switch leaves the built-in features as they were");
    }

    /** A studio whose file turns Developer tools on and whose person switched it off: off now, the page is told, and switching it
     *  on is saved for the next start. */
    private static void builtInStudio(TestContext ctx) {
        int port = SideStudio.quietPort();
        Path data = ctx.tmp().resolve("flag-data-builtin");
        Text.write(data.resolve("configs").resolve("features").resolve("feature-flags.json"), "{\"addons\": {}, \"features\": {\"developer-tools\": true}}");
        Text.write(data.resolve("settings").resolve("feature-flags.json"), "{\"off\": [\"developer-tools\"]}");
        try (SideStudio s = SideStudio.start(TestEnvironment.classes(), SideStudio.env(ctx, data, port, TestEnvironment.ROOT.resolve("user-additional-features")),
                ctx.tmp().resolve("flag-server-builtin.log"), port, "studio with Developer tools allowed")) {
            JsonValue told = s.state().get("config").get("features");
            check(told.get("developer-tools").isFalse(), "switched off by the person: the page is told it's off", told);
            JsonValue dev = s.call("GET", "/api/feature-flags", null).json().get("features").findOrNull(a -> a.str("id").equals("developer-tools"));
            check(dev != null && !dev.truthy("locked") && dev.truthy("user_off") && !dev.truthy("on_now"), "the row: allowed, switched off by you", dev);
            JsonValue after = s.call("POST", "/api/feature-flags", Map.of("id", "developer-tools", "on", true)).json();
            JsonValue dev2 = after.get("features").findOrNull(a -> a.str("id").equals("developer-tools"));
            check(dev2.truthy("on_next") && dev2.truthy("on_now") && !after.truthy("restart"), "switched on: on at once", after);
            check(s.state().get("config").get("features").get("developer-tools").isTrue(), "and the page is told it is on", s.state().get("config").get("features"));
            check(!Text.read(data.resolve("settings").resolve("feature-flags.json")).contains("developer-tools"), "the switch is saved");
        }
    }

    private static void levels(Path dir) {
        addOn(dir.resolve("alpha"), "alpha", null);
        Path beta = dir.resolve("beta");
        addOn(beta, "beta", "user-accessible-features");
        Path inner = beta.resolve("user-accessible-features").resolve("inner one");
        addOn(inner, "beta-inner", null);
        same(ids(dir, Map.of(), Set.of()), Set.of("alpha", "beta", "beta-inner"), "no flags: every add-on on");
        same(ids(dir, Map.of(), Set.of("beta-inner")), Set.of("alpha", "beta"), "a feature inside an add-on switched off alone");
        same(ids(dir, Map.of(), Set.of("beta")), Set.of("alpha"), "an add-on switched off takes its features with it");
        same(ids(dir, Map.of("alpha", false, "beta", true), Set.of()), Set.of("beta", "beta-inner"), "marked false in the file");
        same(ids(dir, Map.of("beta", true), Set.of()), Set.of("alpha", "beta", "beta-inner"), "an add-on the file doesn't name stays on");
        FeatureFlags f = new FeatureFlags(Map.of("beta", false), Set.of());
        check(f.locked(List.of("beta", "beta-inner")) && !f.locked(List.of("alpha")), "a false parent locks what's inside it");
        check(f.withUser("alpha", false).userOff().contains("alpha") && !f.withUser("alpha", false).withUser("alpha", true).userOff().contains("alpha"), "switches change one add-on");
        List<AddOnFolders.Entry> every = AddOnFolders.every(dir);
        check(every.size() == 3 && every.stream().anyMatch(e -> e.id().equals("beta-inner") && e.chain().equals(List.of("beta", "beta-inner"))), "every add-on with its chain", every);
    }

    /** A studio whose file marks voice-studio false and names one that isn't installed, and whose person switched the
     *  drawing desk off: both are missing; the list says why; the false one can't be switched on; switching the desk on is
     *  saved for the next start. */
    private static void wholeStudio(TestContext ctx) {
        int port = SideStudio.quietPort();
        Path data = ctx.tmp().resolve("flag-data");
        Text.write(data.resolve("configs").resolve("features").resolve("feature-flags.json"), "{\"addons\": {\"voice-studio\": false, \"not-installed-here\": false, \"publishing\": true}}");
        Text.write(data.resolve("settings").resolve("feature-flags.json"), "{\"off\": [\"drawing-desk\"]}");
        try (SideStudio s = SideStudio.start(TestEnvironment.classes(), SideStudio.env(ctx, data, port, TestEnvironment.ROOT.resolve("user-additional-features")),
                ctx.tmp().resolve("flag-server.log"), port, "studio with feature flags")) {
            Set<String> ids = Support.set(s.state().get("addons"), "id");
            check(!ids.contains("drawing-desk") && !ids.contains("voice-studio"), "switched off and marked false: both missing", ids);
            check(ids.contains("publishing") && ids.contains("film-editor"), "named true, and not named: on", ids);
            JsonValue list = s.call("GET", "/api/feature-flags", null).json().get("addons");
            JsonValue desk = list.findOrNull(a -> a.str("id").equals("drawing-desk")), voice = list.findOrNull(a -> a.str("id").equals("voice-studio"));
            JsonValue gone = list.findOrNull(a -> a.str("id").equals("not-installed-here"));
            check(desk != null && desk.truthy("user_off") && !desk.truthy("on_now") && !desk.truthy("locked"), "the desk: switched off", desk);
            check(voice != null && voice.truthy("locked") && !voice.truthy("on_now"), "voice studio: off for good", voice);
            check(gone != null && !gone.truthy("present") && gone.truthy("locked"), "named but not installed: off for good", gone);
            check(s.call("POST", "/api/feature-flags", Map.of("id", "voice-studio", "on", true)).status() == 400, "a false add-on can't be switched on");
            check(s.call("POST", "/api/feature-flags", Map.of("id", "no-such-addon", "on", false)).status() == 404, "an unknown add-on");
            JsonValue after = s.call("POST", "/api/feature-flags", Map.of("id", "drawing-desk", "on", true)).json();
            JsonValue desk2 = after.get("addons").findOrNull(a -> a.str("id").equals("drawing-desk"));
            check(desk2.truthy("on_next") && desk2.truthy("on_now") && !after.truthy("restart"), "switched on: on at once", after);
            check(Support.set(s.state().get("addons"), "id").contains("drawing-desk"), "and listed for the page again");
            s.call("POST", "/api/feature-flags", Map.of("id", "drawing-desk", "on", false));
            check(!Support.set(s.state().get("addons"), "id").contains("drawing-desk"), "switched off again: gone at once");
            check(s.call("GET", "/api/drawing-desk/packs", null).status() != 200, "and its routes stop answering");
            s.call("POST", "/api/feature-flags", Map.of("id", "drawing-desk", "on", true));
            check(s.call("GET", "/api/drawing-desk/packs", null).status() == 200, "back on: its routes answer again");
            check(!Text.read(data.resolve("settings").resolve("feature-flags.json")).contains("drawing-desk"), "the switch is saved");
            // (2026-12-24) this file is from before "features" existed: Developer tools stays off for good, and the page is told
            JsonValue dev = after.get("features").findOrNull(a -> a.str("id").equals("developer-tools"));
            check(dev != null && dev.truthy("locked") && !dev.truthy("on_now"), "a file without \"features\": Developer tools off for good", after.get("features"));
            check(s.call("POST", "/api/feature-flags", Map.of("id", "developer-tools", "on", true)).status() == 400, "Developer tools can't be switched on when the file doesn't allow it");
        }
    }

    private static void addOn(Path folder, String id, String holds) {
        Text.write(folder.resolve("addon.json"), "{\"id\": \"" + id + "\", \"name\": \"" + id + "\"" + (holds == null ? "" : ", \"holds\": \"" + holds + "\"") + "}");
    }

    private static void same(Set<String> actual, Set<String> expected, String why) {
        check(actual.equals(expected), why, "expected " + new TreeSet<>(expected) + " but got " + actual);
    }

    private static Set<String> ids(Path dir, Map<String, Boolean> listed, Set<String> off) {
        Set<String> out = new TreeSet<>();
        for (Path f : AddOnFolders.folders(dir, AddOnSwitches.ALL, new FeatureFlags(listed, off)))
            out.add(JsonValue.parse(Text.read(f.resolve("addon.json"))).str("id"));
        return out;
    }
}
