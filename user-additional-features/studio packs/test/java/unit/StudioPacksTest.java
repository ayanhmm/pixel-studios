package addontests.studiopacks.unit;

import pixelstudios.addons.studiopacks.dao.StudioPackDao;
import pixelstudios.addons.studiopacks.web.StudioPacksRoutes;
import pixelstudios.config.Config;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: Studio packs routes (list, make, tags, refused names, delete) on two folders of the test's own: starter packs and the user's. */
public final class StudioPacksTest {
    private StudioPacksTest() {}

    private static Response call(StudioPacksRoutes r, String method, List<String> parts, Map<String, Object> body) {
        return r.route(new Request(method, parts, body, null, null, null));
    }

    public static void run() {
        try {
            Path base = Files.createTempDirectory(Config.ud(), "studio-packs-");
            Path starter = base.resolve("starter"), user = base.resolve("user");
            Files.createDirectories(starter.resolve("basics/files"));
            Files.writeString(starter.resolve("basics/manifest.json"), Json.write(Util.obj("name", "Basics", "tags", List.of("starter"),
                    "items", List.of(Util.obj("kind", "guides", "title", "G", "data", Util.obj("title", "G", "text", "x"))))));
            Files.writeString(starter.resolve("basics/files/a.mp3"), "abc");
            StudioPacksRoutes routes = new StudioPacksRoutes(new StudioPackDao(() -> starter, () -> user));
            List<String> packs = List.of("studio-packs", "packs");

            eq((long) Util.list(Util.map(call(routes, "GET", packs, Map.of()).body()).get("packs")).size(), 1L);

            Map<String, Object> mine = Util.obj("name", "My pack", "tags", List.of("Mine", "mine", "x"),
                    "items", List.of(Util.obj("kind", "guides", "title", "T", "origin", "you", "data", Util.obj("title", "T", "text", "y"))));
            eq((long) call(routes, "POST", packs, mine).status(), 200L);
            check(Files.isRegularFile(user.resolve("my-pack/manifest.json")), "a pack made is kept in the user's folder");
            check(!Files.exists(starter.resolve("my-pack")), "and never in the starter folder");
            eq((long) call(routes, "POST", packs, mine).status(), 409L);
            eq((long) Util.list(Util.map(call(routes, "GET", packs, Map.of()).body()).get("packs")).size(), 2L);
            eq((long) call(routes, "POST", packs, Util.obj("name", "Bad", "items", List.of(Util.obj("kind", "videos", "data", Util.obj())))).status(), 400L);
            eq((long) call(routes, "POST", packs, Util.obj("name", "Empty", "items", List.of())).status(), 400L);

            // only the user's own work: pictures from online libraries, samples, or with no maker named are refused
            java.util.function.BiFunction<String, String, Integer> tryPic = (origin, name) -> call(routes, "POST", packs, Util.obj("name", name, "items", List.of(
                    Util.obj("kind", "images", "title", "P", "origin", origin, "data", Util.obj("name", "P", "svg", "<svg/>"))))).status();
            eq((long) tryPic.apply("openverse", "Pa"), 400L);
            eq((long) tryPic.apply("", "Pb"), 400L);
            eq((long) tryPic.apply("studio pack", "Pc"), 400L);
            eq((long) tryPic.apply("Auto-pilot", "Pd"), 200L);
            eq((long) call(routes, "POST", packs, Util.obj("name", "G", "items", List.of(Util.obj("kind", "guides", "title", "S", "origin", "sample", "data", Util.obj("title", "S", "text", "z"))))).status(), 400L);
            eq((long) call(routes, "POST", packs, Util.obj("name", "Pe", "items", List.of(Util.obj("kind", "images", "title", "P", "origin", "code", "data", Util.obj("name", "P", "svg", "<svg/>", "creator", "Someone"))))).status(), 400L);
            // an Auto-pilot workflow of the user's own goes in; one that comes with the studio doesn't
            java.util.function.BiFunction<String, Boolean, Integer> tryFlow = (name, builtIn) -> call(routes, "POST", packs, Util.obj("name", name, "items", List.of(
                    Util.obj("kind", "workflows", "title", "W", "origin", "you", "data", Util.obj("name", "W", "nodes", List.of(), "built_in", builtIn))))).status();
            eq((long) tryFlow.apply("Wa", false), 200L);
            eq((long) tryFlow.apply("Wb", true), 400L);
            eq((long) call(routes, "DELETE", List.of("studio-packs", "packs", "wa"), Map.of()).status(), 200L);
            eq((long) call(routes, "DELETE", List.of("studio-packs", "packs", "pd"), Map.of()).status(), 200L);
            eq((long) Util.list(Util.map(call(routes, "GET", packs, Map.of()).body()).get("packs")).size(), 2L);

            Response t = call(routes, "POST", List.of("studio-packs", "packs", "my-pack", "tags"), Util.obj("tags", List.of("A", "a", "b")));
            eq((long) t.status(), 200L);
            eq(String.valueOf(Util.map(t.body()).get("tags")), "[a, b]");
            Response st = call(routes, "POST", List.of("studio-packs", "packs", "basics", "tags"), Util.obj("tags", List.of("new")));
            eq((long) st.status(), 200L);
            check(Files.isRegularFile(user.resolve("basics/manifest.json")), "a starter pack's changed tags are kept in the user's folder");
            check(Files.readString(starter.resolve("basics/manifest.json")).contains("starter"), "the starter pack itself is untouched");
            eq((long) Util.list(Util.map(call(routes, "GET", packs, Map.of()).body()).get("packs")).size(), 2L);   // the user's copy wins, no duplicate

            eq((long) call(routes, "GET", List.of("studio-packs", "packs", "basics", "files", "a.mp3"), Map.of()).status(), 200L);   // the file stays in the starter folder
            eq((long) call(routes, "GET", List.of("studio-packs", "packs", "basics", "files", "..%2Fmanifest.json"), Map.of()).status(), 400L);
            eq((long) call(routes, "GET", List.of("studio-packs", "packs", "basics", "files", ".."), Map.of()).status(), 400L);
            eq((long) call(routes, "GET", List.of("studio-packs", "packs", "..", "files", "a.mp3"), Map.of()).status(), 400L);
            eq((long) call(routes, "GET", List.of("studio-packs", "packs", "basics", "files", "none.mp3"), Map.of()).status(), 404L);

            eq((long) call(routes, "DELETE", List.of("studio-packs", "packs", "my-pack"), Map.of()).status(), 200L);
            check(!Files.exists(user.resolve("my-pack")), "its own pack is deleted");
            eq((long) call(routes, "DELETE", List.of("studio-packs", "packs", "my-pack"), Map.of()).status(), 404L);
            eq((long) call(routes, "DELETE", List.of("studio-packs", "packs", "basics"), Map.of()).status(), 200L);   // only the user's changed copy goes: the starter pack comes back as it was
            check(!Files.exists(user.resolve("basics")), "the user's copy of a starter pack is deleted");
            eq((long) call(routes, "DELETE", List.of("studio-packs", "packs", "basics"), Map.of()).status(), 400L);   // the starter pack itself can't be deleted
            check(Files.isDirectory(starter.resolve("basics")), "the starter pack is still there");
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }
}
