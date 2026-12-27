package addontests.openapis;

import pixelstudios.web.addons.SideStudio;
import pixelstudios.web.addons.Support;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Part of the addons group: each open API, and each of its functionalities, can go on its own. */
public final class OpenApiAloneChecks {
    private OpenApiAloneChecks() {}

    public static final Set<String> OPEN_API_SITES = Set.of("wikimedia-commons", "wikimedia-commons-videos", "openverse", "openverse-images", "lottiefiles", "nasa-pictures", "nasa-videos");

    /** Here only Wikimedia Commons' videos stay (with the folders they sit in), and the studio builds (run.sh) and runs. */
    public static void oneOpenApiAlone(TestContext ctx) {
        Path base = ctx.tmp().resolve("one-api");
        Path addons = base.resolve("addons"), app = base.resolve("app");
        Path real = TestEnvironment.ROOT.resolve("user-additional-features").resolve("open apis");
        Path api = Path.of("user-accessible-apis", "wikimedia commons api");
        for (Path outer : List.of(Path.of(""), api)) {   // each outer folder's own files
            Path to = Support.mkdirs(addons.resolve("open apis").resolve(outer));
            try (Stream<Path> inside = Files.list(real.resolve(outer))) {
                for (Path x : inside.toList()) {
                    String name = x.getFileName().toString();
                    if (name.equals("addon.json")) Support.copy(x, to.resolve(name));
                    else if (List.of("server", "page", "logos", "resources").contains(name)) Support.copyTree(x, to.resolve(name));
                }
            } catch (IOException e) {
                throw new AssertionError("cannot list " + real.resolve(outer) + ": " + e);
            }
        }
        Path videos = api.resolve("user-accessible-api-functionalities").resolve("videos");
        Support.copyTree(real.resolve(videos), addons.resolve("open apis").resolve(videos));
        Support.mkdirs(app);
        Support.copyTree(TestEnvironment.ROOT.resolve("src"), app.resolve("src"));
        Support.copy(TestEnvironment.ROOT.resolve("run.sh"), app.resolve("run.sh"));
        Support.copy(TestEnvironment.ROOT.resolve("run.bat"), app.resolve("run.bat"));
        int port = SideStudio.quietPort();
        Map<String, String> env = SideStudio.env(ctx, base.resolve("data"), port, addons);
        env.put("PIXEL_STUDIOS_CLASSES", app.resolve("build/classes").toString());
        env.put("PIXEL_STUDIOS_APP", TestEnvironment.ROOT.toString());

        Consumer<Consumer<SideStudio>> run = checks -> {
            SideStudio.compile(app, env);
            try (SideStudio s = SideStudio.start(app.resolve("build/classes").toString(), env, base.resolve("server.log"), port, "one open API server start")) {
                checks.accept(s);
            }
        };
        run.accept(OpenApiAloneChecks::videosOnly);
        // misplaced folders are ignored, by the loader and the build: an API inside another add-on, a functionality outside
        // its holding folder (its Java would not even compile there without its API)
        Path other = Support.mkdirs(addons.resolve("other tool"));
        Text.write(other.resolve("addon.json"), "{\"id\": \"other-tool\", \"name\": \"Other tool\"}");
        Path openverse = real.resolve("user-accessible-apis").resolve("openverse api");
        Support.copyTree(openverse, other.resolve("user-accessible-apis").resolve("openverse api"));
        Support.copyTree(openverse.resolve("user-accessible-api-functionalities").resolve("sounds"), addons.resolve("open apis").resolve("sounds"));

        run.accept(s -> {
            JsonValue state = s.state();
            check(Support.set(state.get("addons"), "id").equals(Set.of("open-apis-search", "wikimedia-commons-api", "wikimedia-commons-videos", "other-tool")), state.get("addons").strs("id"));
            videosOnly(s);
        });
    }

    private static void videosOnly(SideStudio s) {
        JsonValue state = s.state();
        eq(state.get("generators").filter(g -> g.str("kind").equals("search")).stream().map(g -> g.str("id")).toList(), List.of("wikimedia-commons-videos"), state.get("generators"));
        check(s.call("GET", "/api/commons/search?q=clouds&type=video", null).status() == 200);
        check(s.call("GET", "/api/commons/search?q=moon", null).status() == 404 && s.call("GET", "/api/openverse/search?q=flute", null).status() == 404);
        Set<String> mine = Support.set(state.get("sites"), "id");
        mine.retainAll(OPEN_API_SITES);
        check(mine.equals(Set.of("wikimedia-commons-videos")), mine);
    }
}
