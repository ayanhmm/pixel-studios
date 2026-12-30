package addontests.semanticsearch;

import testsupport.helpers.Api;
import testsupport.helpers.Fixtures;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Programs;
import testsupport.helpers.Steps;
import testsupport.helpers.TestContext;
import testsupport.helpers.Text;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.waitFor;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Test group: semantic_index (2026-12-29, owner). The index in split files read from the studio's to-do list: for each of
 * the 14 kinds an item added, changed and deleted is found (or not) by the next search by meaning with no full check (the
 * checks are turned off), also while search by meaning was off; a model that fails keeps the lines and is tried again; a
 * backup brought back asks for one full check; bad settings refused; the files on disk.
 */
final class SemanticIndexTests {
    private SemanticIndexTests() {}

    private static final String INDEX = "/api/semantic-index";

    private static String q(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    /** The names this search by meaning finds in one source (only those found by meaning). */
    private static List<String> found(String source, String words) {
        JsonValue r = Api.get("/api/search?by=meaning&limit=50&source=" + source + "&q=" + q(words));
        List<String> out = new ArrayList<>();
        for (JsonValue h : r.get("results").list()) if (h.str("by").equals("meaning")) out.add(h.str("name"));
        return out;
    }

    /** One kind: how to add, change and delete an item of it with the words in its name. */
    private record Kind(String source, java.util.function.Function<String, String> add, java.util.function.BiConsumer<String, String> edit, Consumer<String> delete) {}

    static void semanticIndex(TestContext ctx) throws Exception {
        Path folder = ctx.data.resolve("models").resolve("fake-embed-ix");
        Text.write(folder.resolve("serve.py"), Fixtures.fakeEmbedder());
        String python = Programs.must("python3", "-c", "import sys; print(sys.executable)").stdout().strip();
        String eid = ok("/api/local-models", JsonValue.obj("name", "TEST index embedder", "role", "embedder", "type", "service", "start", python + " serve.py --port {port}",
                "port", Programs.freePort(), "health", "/health", "idle_minutes", 10, "start_timeout", 30, "folder", "fake-embed-ix")).str("id");
        JsonValue on = JsonValue.obj();
        for (String s : Api.get(INDEX).get("sources").strs("id")) on.put(s, JsonValue.obj("on", true));
        Steps.refused(INDEX, List.of(JsonValue.obj("max_files", 100), JsonValue.obj("max_files", "64"), JsonValue.obj("todo_max", 7), JsonValue.obj("auto_check", "yes")));
        ok(INDEX, JsonValue.obj("provider", eid, "sources", on, "todo_max", 10, "auto_check", true));
        JsonValue first = waitFor(() -> { JsonValue s = Api.get(INDEX); return s.num("total") > 0 && s.num("indexed") == s.num("total") && !s.truthy("checking") && s.str("check_needed").isEmpty() ? s : null; }, "the first full read", 120);
        check(first.num("files") == 16 && first.num("todo_max") == 10 && first.num("max_files") == 1024 && first.truthy("auto_check"), first);
        Path dir = ctx.data.resolve("semantic-index");
        try (var ls = Files.list(dir)) { check(ls.noneMatch(p -> p.getFileName().toString().startsWith("index-")), "no old single file"); }
        Path mine = dir.resolve(eid.replaceAll("[^A-Za-z0-9_-]", "_"));
        JsonValue info = JsonValue.parse(Files.readString(mine.resolve("info.json")));
        check(info.num("files") == 16 && info.num("dims") == 64 && info.num("items") == first.num("total") && Files.isRegularFile(mine.resolve(info.str("set")).resolve("0015.bin")), info);

        // From here no full check may run by itself: what the searches find, they found through the to-do list
        ok(INDEX, JsonValue.obj("auto_check", false));
        Path pic = ctx.tmp().resolve("ix.png");
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=red:s=64x48", "-frames:v", "1", pic);
        Path tone = Steps.sine(ctx.tmp().resolve("ix.mp3"), "sine=f=440:duration=0.3");
        String project = ok("/api/projects", JsonValue.obj("name", "TEST si home", "topic", "t", "site", "kling", "format", "vertical")).str("id");
        List<Kind> kinds = List.of(
                new Kind("images", n -> Api.okRaw("/api/images/upload?name=" + q(n), pic).str("id"), (id, n) -> ok("/api/images/" + id, JsonValue.obj("name", n)), id -> Api.delete("/api/images/" + id)),
                new Kind("audio", n -> Steps.upload("/api/audio/upload?kind=effect&name=" + q(n), tone, "ix.mp3").str("id"), (id, n) -> ok("/api/audio/" + id, JsonValue.obj("name", n)), id -> Api.delete("/api/audio/" + id)),
                new Kind("videos", n -> Api.okRaw("/api/videos/upload?quality=360&name=" + q(n), ctx.wide).str("id"), (id, n) -> ok("/api/videos/" + id, JsonValue.obj("name", n)), id -> Api.delete("/api/videos/" + id)),
                new Kind("projects", n -> ok("/api/projects", JsonValue.obj("name", n, "topic", "t", "site", "kling", "format", "vertical")).str("id"), (id, n) -> ok("/api/projects", JsonValue.obj("id", id, "name", n)), id -> Api.delete("/api/projects/" + id)),
                new Kind("reels", n -> Api.newReel(project, n, List.of("a"), JsonValue.obj()).str("id"), (id, n) -> ok("/api/reels/" + id, JsonValue.obj("title", n)), id -> Api.delete("/api/reels/" + id)),
                new Kind("movements", n -> ok("/api/movements", JsonValue.obj("name", n, "steps", JsonValue.arr(JsonValue.obj("part", "head", "kind", "nod")))).str("id"),
                        (id, n) -> ok("/api/movements", JsonValue.obj("id", id, "name", n)), id -> Api.delete("/api/movements/" + id)),
                new Kind("poses", n -> ok("/api/poses", JsonValue.obj("name", n, "joints", JsonValue.arr(JsonValue.obj("part", "arm-r", "deg", -90)))).str("id"),
                        (id, n) -> ok("/api/poses", JsonValue.obj("id", id, "name", n)), id -> Api.delete("/api/poses/" + id)),
                new Kind("aspects", n -> ok("/api/aspects", JsonValue.obj("id", "test-si-aspect", "name", n, "tags", "character", "positions",
                        JsonValue.arr(JsonValue.obj("id", "p0", "name", "P0"), JsonValue.obj("id", "p1", "name", "P1")))).str("id"),
                        (id, n) -> ok("/api/aspects", JsonValue.obj("id", id, "name", n, "tags", "character", "positions", JsonValue.arr(JsonValue.obj("id", "p0", "name", "P0"), JsonValue.obj("id", "p1", "name", "P1")))),
                        id -> Api.delete("/api/aspects/" + id)),
                new Kind("templates", n -> ok("/api/templates", JsonValue.obj("name", n, "from", "story-card")).str("id"), (id, n) -> ok("/api/templates", JsonValue.obj("id", id, "name", n)), id -> Api.delete("/api/templates/" + id)),
                new Kind("blocks", n -> ok("/api/templates/blocks", JsonValue.obj("from", "el-fly", "name", n)).str("id"), (id, n) -> ok("/api/templates/blocks", JsonValue.obj("id", id, "from", "el-fly", "name", n)),
                        id -> Api.delete("/api/templates/blocks/" + id)),
                new Kind("instructions", n -> ok("/api/instructions", JsonValue.obj("title", n, "text", "A rule.")).str("id"), (id, n) -> ok("/api/instructions/" + id, JsonValue.obj("title", n)), id -> Api.delete("/api/instructions/" + id)),
                new Kind("styles", n -> ok("/api/styles", JsonValue.obj("header", "TEST si", "title", n, "text", "A style.")).str("id"), (id, n) -> ok("/api/styles/" + id, JsonValue.obj("title", n)), id -> Api.delete("/api/styles/" + id)),
                new Kind("guides", n -> ok("/api/guides", JsonValue.obj("title", n, "group", "Characters & rigs", "when", "testing", "text", "1. A step.")).str("id"), (id, n) -> ok("/api/guides/" + id, JsonValue.obj("title", n)),
                        id -> Api.delete("/api/guides/" + id)));
        for (Kind k : kinds) {
            String was = "TEST si kitten " + k.source(), now = "TEST si rocket " + k.source();
            String id = k.add().apply(was);
            check(found(k.source(), "meow").contains(was), k.source() + ": a new item is found by the next search");
            k.edit().accept(id, now);
            List<String> after = found(k.source(), "galaxy");
            check(after.contains(now) && !found(k.source(), "meow").contains(was), k.source() + ": its change is found: " + after);
            k.delete().accept(id);
            check(!found(k.source(), "galaxy").contains(now), k.source() + ": a deleted item isn't found");
        }
        // the ready-made shapes: a pack brought in (the studio has no change or delete for one)
        String pack = "TEST si pack " + Long.toHexString(System.nanoTime());
        ok("/api/drawing-desk/packs/import", JsonValue.obj("pack", JsonValue.obj("name", pack, "for", JsonValue.arr("object"), "categories", JsonValue.arr(JsonValue.obj("name", "Things", "viewBox", "0 0 10 10",
                "shapes", JsonValue.arr(JsonValue.obj("name", "TEST si kitten shape", "svg", "<svg xmlns=\"http://www.w3.org/2000/svg\"><rect width=\"5\" height=\"5\"/></svg>")))))));
        check(found("readymades", "meow").contains("TEST si kitten shape"), "readymades: a pack brought in is found");
        Files.deleteIfExists(testsupport.helpers.TestEnvironment.ROOT.resolve("user-additional-features/drawing desk/user-data/imported-shapes")
                .resolve(pack.toLowerCase().replaceAll("[^a-z0-9-]", "-") + ".json"));   // the test's own pack, kept beside the add-on
        Files.deleteIfExists(testsupport.helpers.TestEnvironment.ROOT.resolve("user-additional-features/drawing desk/user-data/imported-shapes")
                .resolve(pack.toLowerCase().replaceAll("[^a-z0-9-]", "-") + ".index.json"));
        JsonValue quiet = Api.get(INDEX);
        check(quiet.str("check_needed").isEmpty() && !quiet.truthy("checking") && quiet.num("waiting") == 0 && quiet.num("indexed") == quiet.num("total"),
                quiet.str("check_needed") + " | " + quiet.get("checking") + " | " + quiet.get("waiting") + " | " + quiet.get("sources").filter(x -> x.num("waiting") > 0));

        // Search by meaning off: the studio's list keeps growing; back on, the same embedder reads it with no full check
        ok(INDEX, JsonValue.obj("provider", ""));
        String rule = ok("/api/instructions", JsonValue.obj("title", "TEST si puppy rule", "text", "A rule.")).str("id");
        String gone = ok("/api/instructions", JsonValue.obj("title", "TEST si mountain rule", "text", "A rule.")).str("id");
        Api.delete("/api/instructions/" + gone);
        check(Api.get(INDEX).num("waiting") == 0 || !Api.get(INDEX).truthy("ready"), "off: nothing is read");
        ok(INDEX, JsonValue.obj("provider", eid));
        JsonValue back = Api.get(INDEX);
        check(back.str("check_needed").isEmpty() && back.get("sources").byId("instructions").num("waiting") >= 1, back.str("check_needed") + " | " + back.get("sources").byId("instructions"));
        check(found("instructions", "bark").contains("TEST si puppy rule") && !found("instructions", "peak").contains("TEST si mountain rule"), "read from the list after being off");

        // The model fails: the line stays, the search still answers, and it is read once the model answers again
        ok("/api/instructions/" + rule, JsonValue.obj("title", "TEST si FAIL fire rule"));
        JsonValue broke = Api.get("/api/search?by=meaning&source=instructions&q=" + q("flames"));
        check(broke.get("results").all(h -> !h.str("name").contains("FAIL")), broke);
        JsonValue kept = Api.get(INDEX);
        check(kept.get("sources").byId("instructions").num("waiting") >= 1 && !kept.str("problem").isEmpty(), kept);
        ok("/api/instructions/" + rule, JsonValue.obj("title", "TEST si fire rule"));
        waitFor(() -> found("instructions", "flames").contains("TEST si fire rule") ? true : null, "the model to be tried again", 60);
        Api.delete("/api/instructions/" + rule);

        // A backup brought back: one full check is needed (the checks are off, so the page says so and searches still work)
        JsonValue whole = ok("/api/backup/export", JsonValue.obj("projects", JsonValue.arr(project), "label", "TEST si backup"));
        byte[] zip = Files.readAllBytes(ctx.data.resolve(whole.str("file")));
        JsonValue ins = Http.raw("POST", "/api/backup/inspect", zip, Map.of("X-Filename", "si.zip")).json();
        ok("/api/backup/import", JsonValue.obj("token", ins.get("token"), "projects", JsonValue.arr(project)));
        JsonValue wants = Api.get(INDEX);
        for (int k = 0; k < 30 && !wants.str("check_needed").contains("backup"); k++) { found("templates", "meow"); Thread.sleep(500); wants = Api.get(INDEX); }   // (a search reads the list unless a reading is already under way)
        check(wants.str("check_needed").contains("backup"), "check_needed " + wants.str("check_needed") + " | problem " + wants.str("problem") + " | waiting " + wants.get("waiting") + " syncing " + wants.get("syncing"));
        check(!wants.truthy("checking"), wants);
        check(Http.call("GET", "/api/search?by=meaning&source=templates&q=x").status() == 200, "searches still work");
        ok(INDEX, JsonValue.obj("auto_check", true));
        waitFor(() -> { JsonValue s = Api.get(INDEX); return s.str("check_needed").isEmpty() && !s.truthy("checking") && s.num("waiting") == 0 ? s : null; }, "the full check", 120);

        // Check everything now, and fewer files at most: joined at the next save
        ok(INDEX + "/check");
        waitFor(() -> { JsonValue s = Api.get(INDEX); return !s.truthy("checking") && s.num("waiting") == 0 ? s : null; }, "the check asked for", 120);
        eq(Api.get(INDEX).num("files"), 16);
        ok(INDEX, JsonValue.obj("max_files", 64));
        eq(Api.get(INDEX).num("max_files"), 64);

        ok(INDEX, JsonValue.obj("provider", "", "max_files", 1024, "todo_max", 25));
        ok("/api/local-models/" + eid + "/stop");
        Api.delete("/api/local-models/" + eid);
        Api.delete("/api/projects/" + project);
    }
}
