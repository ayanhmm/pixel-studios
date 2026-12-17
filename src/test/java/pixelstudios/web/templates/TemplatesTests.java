package pixelstudios.web.templates;

import pixelstudios.web.catalog.Calls;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: templates (what scenes do with them is in TemplateUse). */
final class TemplatesTests {
    private TemplatesTests() {}

    private static JsonValue templates() { return state().get("templates"); }

    /** A block's setting of this name. */
    private static JsonValue setting(JsonValue block, String key) { return block.get("settings").find(s -> s.str("key").equals(key)); }

    /**
     * Resources → Templates: built-in blocks and templates, your own copies, what a template needs, and templates on
     * projects, videos and scenes (with a scene's own parts).
     */
    static void templates(TestContext ctx) {
        JsonValue all = templates();
        List<String> kinds = all.get("kinds").map(k -> k.get(0).str());
        eq(kinds, List.of("layout", "background", "character", "things", "big_text", "captions", "camera", "transition", "sound", "bg_element"), kinds);   // bg_element: not a slot (2026-12-01)
        check(kinds.stream().allMatch(k -> all.get("blocks").any(b -> b.str("kind").equals(k) && b.truthy("builtin"))));
        tags(ctx, all);
        // things keep moving once they're in: Moves (with auto, sway, pulse…) and How much, on every placement but "none"
        for (JsonValue b : all.get("blocks").filter(b -> b.str("kind").equals("things") && !b.str("id").equals("things-none"))) {
            JsonValue keys = JsonValue.obj();
            for (JsonValue s : b.get("settings")) keys.put(s.str("key"), s);
            check(!keys.has("bob") && keys.has("move") && keys.has("amount"), b.get("id"));
            check(Set.of("auto", "still", "sway", "wiggle", "breathe", "spin", "tilt", "pulse", "float").equals(Set.copyOf(keys.get("move").get("options").strs())), b.get("id"));
            check(b.get("instruction").contains("{move}") && b.get("instruction").contains("{amount}"), b.get("id"));
        }
        check(all.get("templates").list().stream().filter(t -> t.truthy("builtin")).allMatch(t -> t.get("slots").contains("things")));
        JsonValue sc = all.get("templates").byId("story-card");
        check(sc.truthy("builtin") && sc.get("needs").is(JsonValue.obj("characters", 1, "place", "required", "text", "optional")), sc.get("needs"));
        check(all.get("templates").byId("two-characters").get("needs").get("characters").is(2));
        eq(all.get("templates").byId("caption-punch").get("needs"), JsonValue.obj("characters", 0, "place", "none", "text", "required"));
        // built-in ones stay as they are; copies are yours
        check(Calls.post("/api/templates", JsonValue.obj("id", "story-card", "name", "x")) == 400);
        check(Calls.post("/api/templates/blocks", JsonValue.obj("id", "slow-zoom-in", "name", "x")) == 400);
        check(Calls.deleteStatus("/api/templates/story-card") == 400);
        for (JsonValue bad : JsonValue.arr(JsonValue.obj("from", "slow-zoom-in", "values", JsonValue.obj("to", 999)), JsonValue.obj("from", "slow-zoom-in", "values", JsonValue.obj("speed", 1)),
                JsonValue.obj("from", "gold-fade", "values", JsonValue.obj("colour", "gold")), JsonValue.obj("from", "gold-fade", "values", JsonValue.obj("font", "comic-neue")),
                JsonValue.obj("from", "pan-left", "values", JsonValue.obj("direction", "up")), JsonValue.obj("from", "nope")))
            check(Calls.post("/api/templates/blocks", bad) == 400, bad);
        JsonValue fast = ok("/api/templates/blocks", JsonValue.obj("from", "slow-zoom-in", "name", "Fast zoom", "values", JsonValue.obj("duration", 2, "to", 130)));
        check(!fast.truthy("builtin") && fast.str("base").equals("slow-zoom-in") && fast.str("kind").equals("background"));
        check(setting(fast, "to").get("default").is(130));
        fast = ok("/api/templates/blocks", JsonValue.obj("id", fast.str("id"), "values", JsonValue.obj("to", 125)));
        check(setting(fast, "to").get("default").is(125) && setting(fast, "duration").get("default").is(2));
        // a template of your own: from a built-in one, with a block changed and settings of its own
        check(Calls.post("/api/templates", JsonValue.obj("name", "Bad", "slots", JsonValue.obj("layout", "one-centre"))) == 400);   // every slot needs a block
        check(Calls.post("/api/templates", JsonValue.obj("from", "story-card", "name", "Story card")) == 400);        // names are unique
        check(Calls.post("/api/templates", JsonValue.obj("from", "story-card", "name", "Mine", "slots", JsonValue.obj("background", "pop-in"))) == 400);   // wrong kind
        check(Calls.post("/api/templates", JsonValue.obj("from", "story-card", "name", "Mine", "settings", JsonValue.obj("background", JsonValue.obj("blur", 3)))) == 400);
        JsonValue mine = ok("/api/templates", JsonValue.obj("from", "story-card", "name", "Quick story", "slots", JsonValue.obj("background", "Fast zoom", "layout", "two-facing"),
                "settings", JsonValue.obj("background", JsonValue.obj("duration", 1.5), "captions", JsonValue.obj("highlight", "#ff0000"))));
        check(mine.get("slots").get("background").is(fast.str("id")) && mine.get("needs").get("characters").is(2) && !mine.truthy("builtin"), mine);
        check(Calls.deleteStatus("/api/templates/blocks/" + fast.str("id")) == 400);   // used by "Quick story"
        TemplateUse.onProjectsAndScenes(mine, fast);
        backup(ctx);
    }

    /** Your own tags on any template or block, built-in ones too (user-data/templates/tags.json), to filter by. */
    private static void tags(TestContext ctx, JsonValue all) {
        JsonValue t0 = all.get("templates").get(0), b0 = all.get("blocks").get(0);
        check(t0.get("tags").is(JsonValue.arr()) && b0.get("tags").is(JsonValue.arr()));
        String tid = t0.str("id"), bid = b0.str("id");
        eq(ok("/api/templates/tags", JsonValue.obj("id", tid, "tags", "Facts, Hindi,facts")).get("tags"), JsonValue.arr("facts", "hindi"));
        ok("/api/templates/tags", JsonValue.obj("id", bid, "tags", JsonValue.arr("calm")));
        JsonValue now = templates();
        check(now.get("templates").byId(tid).get("tags").is(JsonValue.arr("facts", "hindi")) && now.get("blocks").byId(bid).get("tags").is(JsonValue.arr("calm")));
        check(Calls.post("/api/templates/tags", JsonValue.obj("id", "nope", "tags", "x")) == 404);
        check(Calls.post("/api/templates/tags", JsonValue.obj("id", tid, "tags", JsonValue.arr("x".repeat(31)))) == 400);
        ok("/api/templates/tags", JsonValue.obj("id", bid, "tags", ""));
        eq(templates().get("blocks").byId(bid).get("tags"), JsonValue.arr());
        check(Files.exists(ctx.data.resolve("catalog/tags.json")));
    }

    /** Your own templates and blocks go into a backup (extras) and come back from it. */
    private static void backup(TestContext ctx) {
        JsonValue blk = ok("/api/templates/blocks", JsonValue.obj("from", "gold-fade", "name", "Backup gold"));
        JsonValue tp = ok("/api/templates", JsonValue.obj("from", "title-card", "name", "Backup title", "slots", JsonValue.obj("big_text", blk.str("id"))));
        String tid = tp.str("id"), bid = blk.str("id");
        List<String> ps = state().get("projects").strs("id").stream().limit(1).toList();
        JsonValue ex = ok("/api/backup/export", JsonValue.obj("projects", ps, "extras", true, "media", false));
        Path zip = ctx.data.resolve(ex.str("file"));
        List<String> names;
        try (ZipFile z = new ZipFile(zip.toFile())) {
            names = z.stream().map(ZipEntry::getName).toList();
        } catch (IOException e) {
            throw new AssertionError("cannot read " + zip + ": " + e);
        }
        check(names.contains("catalog/templates/" + tid + ".json") && names.contains("catalog/blocks/big_text/" + bid + ".json"),
                names.stream().filter(n -> n.startsWith("catalog")).toList());
        Api.delete("/api/templates/" + tid);
        Api.delete("/api/templates/blocks/" + bid);
        Http.Res ins = Calls.upload("/api/backup/inspect", Text.bytes(zip), "b.zip");
        ok("/api/backup/import", JsonValue.obj("token", ins.json().str("token"), "projects", JsonValue.arr()));
        JsonValue back = templates();
        check(back.get("templates").any(t -> t.str("id").equals(tid)) && back.get("blocks").any(b -> b.str("id").equals(bid)));
        Api.delete("/api/templates/" + tid);
        Api.delete("/api/templates/blocks/" + bid);
    }
}
