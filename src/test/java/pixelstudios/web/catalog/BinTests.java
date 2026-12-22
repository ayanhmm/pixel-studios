package pixelstudios.web.catalog;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Fixtures;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static testsupport.helpers.Api.get;
import static testsupport.helpers.Api.newReel;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test groups: bin (Recently deleted), library_tags. */
final class BinTests {
    private BinTests() {}

    private static JsonValue bin() { return get("/api/bin"); }

    /** What went into the bin since the group started. */
    private static List<JsonValue> added(Set<String> start) { return bin().get("items").filter(x -> !start.contains(x.str("id"))); }

    private static List<String> ids(List<JsonValue> items) { return items.stream().map(x -> x.str("id")).toList(); }

    /**
     * Recently deleted: what's deleted moves into work/bin/ with its files; restore puts it back (and the studio reads
     * it again), delete for good removes it; many at once; a video can't come back before its project.
     */
    static void bin(TestContext ctx) {
        Path data = ctx.data;
        Path index = data.resolve("media/image-index.json");
        Set<String> start = new LinkedHashSet<>(bin().get("items").strs("id"));
        JsonValue img = ok("/api/images/code", JsonValue.obj("name", "Bin test", "svg", Fixtures.RIGGED, "tags", JsonValue.arr("thing")));
        String iid = img.str("id");
        Api.delete("/api/images/" + iid);
        check(!Files.exists(data.resolve(img.str("file"))) && !state().get("images").strs("id").contains(iid));
        List<JsonValue> now = added(start);
        check(now.size() == 1, "one new thing in the bin", now);
        JsonValue it = now.get(0);
        check(it.str("kind").equals("image") && it.str("name").equals("Bin test") && it.num("bytes") > 0 && it.get("files").contains(img.str("file")), it);
        check(Files.exists(data.resolve("work/bin").resolve(it.str("id")).resolve("files").resolve(img.str("file"))));
        check(!Text.read(index).contains(iid));
        JsonValue r = ok("/api/bin/restore", JsonValue.obj("ids", JsonValue.arr(it.str("id"))));
        check(r.get("done").is(JsonValue.arr(it.str("id"))) && !r.truthy("failed") && Files.exists(data.resolve(img.str("file"))) && added(start).isEmpty());
        check(state().get("images").strs("id").contains(iid) && Text.read(index).contains(iid));
        // a project, its video and one of its scenes: restored together in the right order (asked in any order)
        JsonValue pr = ok("/api/projects", JsonValue.obj("name", "Bin project", "topic", "t", "site", "kling", "format", "vertical"));
        JsonValue rr = newReel(pr.str("id"), "Bin video", List.of("one", "two"));
        String rid = rr.str("id"), c0 = rr.get("clips").get(0).str("id"), c1 = rr.get("clips").get(1).str("id");
        Api.delete("/api/reels/" + rid + "/clips/" + c0);
        eq(reel(rid).get("clips").strs("id"), List.of(c1));
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + pr.str("id"));
        JsonValue xs = JsonValue.obj();
        for (JsonValue x : added(start)) xs.put(x.str("kind"), x);
        check(xs.keys().equals(Set.of("clip", "video", "project")) && xs.get("project").str("name").equals("Bin project") && xs.get("video").str("name").equals("Bin video"), xs);
        r = ok("/api/bin/restore", JsonValue.obj("ids", JsonValue.arr(xs.get("video").str("id"))));   // its project is still deleted
        check(!r.truthy("done") && r.get("failed").get(0).str("error").contains("project"), r);
        r = ok("/api/bin/restore", JsonValue.obj("ids", JsonValue.arr(xs.get("clip").str("id"), xs.get("video").str("id"), xs.get("project").str("id"), "d-00000000")));
        check(r.get("done").size() == 3 && r.get("failed").strs("id").equals(List.of("d-00000000")), r);
        check(state().get("projects").strs("id").contains(pr.str("id")) && reel(rid).get("clips").strs("id").equals(List.of(c0, c1)));
        // deleted for good: gone from the bin and from the Mac
        JsonValue ins = ok("/api/instructions", JsonValue.obj("title", "Bin rule", "text", "x"));
        Api.delete("/api/instructions/" + ins.str("id"));
        Api.delete("/api/images/" + iid);
        List<String> ids = ids(added(start));
        check(ids.size() == 2);
        r = ok("/api/bin/delete", JsonValue.obj("ids", ids));
        check(r.get("done").strs().stream().sorted().toList().equals(ids.stream().sorted().toList()) && added(start).isEmpty()
                && ids.stream().noneMatch(i -> Files.exists(data.resolve("work/bin").resolve(i))) && !Files.exists(data.resolve(img.str("file"))));
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + pr.str("id"));
        ok("/api/bin/delete", JsonValue.obj("ids", new ArrayList<>(ids(added(start)))));
        check(testsupport.helpers.Http.call("POST", "/api/bin/restore", JsonValue.obj("ids", JsonValue.arr("../x"))).json().truthy("failed"));
    }

    /**
     * 2026-12-01: hashtag sets and captions have tags like other cards (lower-cased, at most 12 of 30 characters);
     * an edit without tags keeps them, [] clears them.
     */
    static void libraryTags(TestContext ctx) {
        JsonValue x = ok("/api/library", JsonValue.obj("kind", "hashtags", "name", "TEST tags", "text", "#a #b", "tags", JsonValue.arr("Nature", "reels", "nature")));
        check(x.get("tags").is(JsonValue.arr("nature", "reels")), x);
        x = ok("/api/library", JsonValue.obj("id", x.str("id"), "text", "#a #b #c"));
        check(x.get("tags").is(JsonValue.arr("nature", "reels")) && x.str("text").equals("#a #b #c"), x);
        x = ok("/api/library", JsonValue.obj("id", x.str("id"), "tags", JsonValue.arr()));
        check(!x.has("tags"), x);
        check(Calls.post("/api/library", JsonValue.obj("kind", "caption", "name", "TEST t2", "text", "hi", "tags", JsonValue.arr("x".repeat(31)))) == 400);
        Api.delete("/api/library/" + x.str("id"));
        // (2026-12-21) each tag gets a 16-hex id the first time the page asks, and keeps it; the studio's state carries them
        JsonValue ids = ok("/api/tag-ids", JsonValue.obj("names", JsonValue.arr("nature", "reels")));
        String nature = ids.get("ids").str("nature");
        check(nature.matches("tag-[0-9a-f]{16}") && !ids.get("ids").str("reels").equals(nature), ids);
        check(ok("/api/tag-ids", JsonValue.obj("names", JsonValue.arr("nature"))).get("ids").str("nature").equals(nature));
        check(get("/api/tag-ids").get("ids").str("nature").equals(nature) && state().get("tag_ids").str("nature").equals(nature));
        check(Calls.post("/api/tag-ids", JsonValue.obj("names", "nature")) == 400);
    }
}
