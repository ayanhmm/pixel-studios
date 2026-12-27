package addontests.devtests.unit;

import pixelstudios.addons.devtests.dao.TestCaseDao;
import pixelstudios.addons.devtests.dao.TestResultDao;
import pixelstudios.addons.devtests.service.TestCaseServiceImpl;
import pixelstudios.addons.devtests.service.TestResultServiceImpl;
import pixelstudios.addons.devtests.validation.TestCaseValidator;
import pixelstudios.addons.devtests.web.TestStudioRoutes;
import pixelstudios.config.Config;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import testsupport.helpers.TestEnvironment;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Unit tests: the Dev test studio's cases, folders, results and screenshots, on folders of the test's own; and the cases that come with it. */
public final class DevTestStudioTest {
    private DevTestStudioTest() {}

    private static TestStudioRoutes routes;

    private static Response call(String method, Map<String, Object> body, String... parts) { return send(method, body, null, parts); }
    private static Response send(String method, Map<String, Object> body, Path upload, String... parts) {
        List<String> p = new ArrayList<>(List.of("dev-test-studio"));
        p.addAll(List.of(parts));
        return routes.route(new Request(method, p, body, null, upload, null));
    }
    private static Map<String, Object> ok(Response r) { check(r != null && r.status() == 200, "answered", r == null ? "no route" : r.body()); return Util.map(r.body()); }
    private static void refused(int status, Response r) { eq((long) r.status(), (long) status, r.body()); }
    private static Map<String, Object> aCase(Object... more) {
        Map<String, Object> c = Util.obj("name", "Mine", "description", "why", "steps", "one\n\n two ", "expect", "it shows", "folders", List.of("Workshop / Drawing  desk", "Before a push"));
        c.putAll(Util.obj(more));
        return c;
    }

    public static void run() {
        try {
            Path base = Files.createTempDirectory(Config.ud(), "dev-tests-"), built = Files.createDirectories(base.resolve("built")), user = base.resolve("user");
            Files.writeString(built.resolve("area.json"), Json.write(Util.obj("cases", List.of(aCase("id", "b-one", "name", "Built", "steps", List.of("go"), "folders", List.of("Workshop/Cover maker"))))));
            TestResultDao results = new TestResultDao(() -> user);
            routes = new TestStudioRoutes(new TestCaseServiceImpl(new TestCaseDao(() -> built, () -> user), results), new TestResultServiceImpl(results));
            String id = ownCases(user);
            builtInCases(user);
            folders();
            runs(base, user, id);
            deleting(user, id);
            shipped();
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    private static String ownCases(Path user) {
        Map<String, Object> c = ok(call("POST", aCase(), "cases"));
        String id = Util.str(c, "id");
        eq(String.valueOf(c.get("steps")), "[one, two]", "a step on each line, empty lines left out");
        eq(String.valueOf(c.get("folders")), "[Workshop/Drawing desk, Before a push]");
        check(Files.isRegularFile(user.resolve("cases/" + id + ".json")), "kept in the user's folder");
        refused(400, call("POST", aCase("name", " "), "cases"));
        refused(400, call("POST", aCase("steps", ""), "cases"));
        refused(400, call("POST", aCase("expect", ""), "cases"));
        refused(400, call("POST", aCase("folders", List.of("a/b/c/d/e")), "cases"));
        refused(404, call("GET", Util.obj(), "cases", "../../x"));
        eq(Util.str(ok(call("POST", Util.obj("name", "Renamed"), "cases", id)), "expect"), "it shows", "only what is sent changes");
        return id;
    }

    private static void builtInCases(Path user) {
        eq(Util.str(ok(call("GET", Util.obj(), "cases", "b-one")), "from"), "studio");
        refused(400, call("DELETE", Util.obj(), "cases", "b-one"));
        eq(Util.str(ok(call("POST", Util.obj("name", "My words"), "cases", "b-one")), "from"), "changed");
        check(Files.isRegularFile(user.resolve("cases/b-one.json")), "a changed built-in case is the user's own copy");
        eq(Util.str(ok(call("DELETE", Util.obj(), "cases", "b-one")), "name"), "Built", "undone: the one that comes with it is back");
        Map<String, Object> copy = ok(call("POST", Util.obj(), "cases", "b-one", "duplicate"));
        eq(Util.str(copy, "from") + " " + Util.str(copy, "name"), "yours Built (copy)");
        ok(call("DELETE", Util.obj(), "cases", Util.str(copy, "id")));
        ok(call("POST", Util.obj(), "cases", Util.str(copy, "id"), "delete-for-good"));
    }

    private static void folders() {
        check(Util.list(ok(call("GET", Util.obj(), "cases")).get("folders")).containsAll(List.of("Workshop", "Workshop/Drawing desk", "Workshop/Cover maker", "Before a push")), "the folders around a case's folder are there too");
        ok(call("POST", Util.obj("path", "Empty"), "folders"));
        refused(400, call("POST", Util.obj("path", "Empty"), "folders"));
        refused(400, call("POST", Util.obj("from", "Workshop", "path", "Tools"), "folders"));   // a built-in case is in it
        List<Object> now = Util.list(ok(call("POST", Util.obj("from", "Before a push", "path", "Pushing/Last look"), "folders")).get("folders"));
        check(now.contains("Pushing/Last look") && !now.contains("Before a push"), "renamed, its cases with it", now);
        refused(400, call("POST", Util.obj("path", "Pushing"), "folders", "delete"));
        check(!Util.list(ok(call("POST", Util.obj("path", "Empty"), "folders", "delete")).get("folders")).contains("Empty"), "an empty folder goes");
    }

    private static void runs(Path base, Path user, String id) throws IOException {
        eq(String.valueOf(ok(call("GET", Util.obj(), "summary"))), "{cases=2, pass=0, fail=0, blocked=0, stale=2}");
        refused(400, call("POST", Util.obj("result", "fine"), "cases", id, "results"));
        refused(400, call("POST", Util.obj("result", "fail"), "cases", id, "results"));
        refused(404, call("POST", Util.obj("result", "pass"), "cases", "no-such", "results"));
        ok(call("POST", Util.obj("result", "pass", "by", "Claude Code"), "cases", id, "results"));
        String run = Util.str(ok(call("POST", Util.obj("result", "fail", "reason", "it was blank"), "cases", id, "results")), "id");
        Map<String, Object> c = ok(call("GET", Util.obj(), "cases", id));
        eq((long) Util.list(c.get("results")).size(), 2L);
        eq(Util.str(Util.map(c.get("last")), "reason"), "it was blank", "the newest first");
        eq((long) Util.num(ok(call("GET", Util.obj(), "summary")), "fail"), 1L);
        Path text = Files.writeString(base.resolve("not-a-picture.png"), "hello there"), png = base.resolve("a.txt");
        Files.write(png, new byte[] {(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10, 0});
        refused(400, send("POST", Util.obj(), text, "cases", id, "results", run, "screenshot"));   // by what is in it, not its name
        ok(send("POST", Util.obj(), png, "cases", id, "results", run, "screenshot"));
        check(Util.str(ok(call("GET", Util.obj(), "cases", id, "results", run, "screenshot")), "data").startsWith("data:image/png;base64,"), "the screenshot comes back");
        check(TestStudioRoutes.isScreenshot("POST", List.of("dev-test-studio", "cases", id, "results", run, "screenshot")) && !TestStudioRoutes.isScreenshot("GET", List.of("dev-test-studio", "cases")), "only a screenshot is an upload");
        ok(call("DELETE", Util.obj(), "cases", id, "results", run));
        check(!Files.exists(user.resolve("screenshots/" + run + ".png")), "a deleted result takes its picture along");
        for (int i = 0; i < TestResultDao.MOST + 3; i++) ok(call("POST", Util.obj("result", "pass"), "cases", id, "results"));
        eq((long) Util.list(ok(call("GET", Util.obj(), "cases", id)).get("results")).size(), (long) TestResultDao.MOST, "only the newest are kept");
    }

    private static void deleting(Path user, String id) {
        ok(call("DELETE", Util.obj(), "cases", id));
        refused(404, call("GET", Util.obj(), "cases", id));
        eq((long) Util.list(ok(call("GET", Util.obj(), "cases")).get("deleted")).size(), 1L);
        eq(Util.str(ok(call("POST", Util.obj(), "cases", id, "restore")), "name"), "Renamed");
        refused(404, call("POST", Util.obj(), "cases", id, "delete-for-good"));   // only one that is deleted
        ok(call("DELETE", Util.obj(), "cases", id));
        ok(call("POST", Util.obj(), "cases", id, "delete-for-good"));
        check(!Files.exists(user.resolve("cases/" + id + ".json")) && !Files.exists(user.resolve("results/" + id + ".json")), "gone with its results");
    }

    /** The cases in test-cases/: whole, each id once, every one in a folder and saying why it is here, and with nothing private in them. */
    private static void shipped() throws IOException {
        Path dir = TestEnvironment.ROOT.resolve("user-additional-features/dev test studio/test-cases");
        if (!Files.isDirectory(dir)) return;
        Set<String> ids = new HashSet<>();
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "*.json")) {
            for (Path f : ds) {
                String text = Files.readString(f);
                check(!text.contains("/Users/") && !text.matches("(?s).*[\\w.]+@[\\w-]+\\.(com|in|org).*"), "no private path or address in " + f.getFileName());
                for (Map<String, Object> c : Util.maps(Json.parseObject(text).get("cases"))) {
                    String id = Util.str(c, "id"), where = f.getFileName() + " " + id;
                    check(TestCaseDao.isId(id) && ids.add(id), "a plain id, used once", where);
                    eq(TestCaseValidator.error(c), null, where);
                    check(!Util.str(c, "description").isEmpty() && !Util.list(c.get("folders")).isEmpty(), "it says why it is here, and is in a folder", where);
                }
            }
        }
    }
}
