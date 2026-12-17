package addontests.player3d;

import pixelstudios.web.addons.SideStudio;
import pixelstudios.web.addons.Support;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
import testsupport.helpers.TempDirs;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

import static testsupport.helpers.Check.check;

/**
 * The studio built (run.sh) with the 3D player, and of its nested add-ons only the ones named, on fresh data.
 * (2026-12-09: each nested add-on must drop out cleanly when its folder is gone.)
 */
final class PlayerVariant {
    private PlayerVariant() {}

    private static Predicate<Path> named(String... names) {
        List<String> l = List.of(names);
        return p -> l.contains(p.getFileName().toString());
    }

    /** checks.accept(studio, its state) while it runs. */
    static void run(TestContext ctx, String name, List<String> keep, BiConsumer<SideStudio, JsonValue> checks) {
        Path base = ctx.tmp().resolve("player-" + name);
        Path addons = base.resolve("addons"), app = base.resolve("app"), data = base.resolve("data");
        Path real = TestEnvironment.ROOT.resolve("user-additional-features").resolve("3d player");
        Path player = addons.resolve("3d player");
        Support.copyTree(real, player, named("user-accessible-features", "user-data"));
        for (String k : keep)
            Support.copyTree(real.resolve("user-accessible-features").resolve(k), player.resolve("user-accessible-features").resolve(k), named("user-data"));
        Support.mkdirs(data);
        int port = SideStudio.quietPort();
        Map<String, String> env = SideStudio.env(ctx, data, port, addons);
        SideStudio.build(app, env);
        try (SideStudio s = SideStudio.start(app.resolve("build/classes").toString(), env, base.resolve("server.log"), port, name + " 3D player server start")) {
            checks.accept(s, s.state());
        }
        String log = Support.lenient(base.resolve("server.log"));
        check(!log.contains("Exception"), Support.tail(log, 1500));
        TempDirs.remove(app);
    }
}
