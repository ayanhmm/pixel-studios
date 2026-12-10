package pixelstudios.web.catalog;

import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.Fixtures;
import testsupport.helpers.J;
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

    private static J bin() { return get("/api/bin"); }

    /** What went into the bin since the group started. */
    private static List<J> added(Set<String> start) { return bin().get("items").filter(x -> !start.contains(x.str("id"))); }

    private static List<String> ids(List<J> items) { return items.stream().map(x -> x.str("id")).toList(); }

    /**
     * Recently deleted: what's deleted moves into work/bin/ with its files; restore puts it back (and the studio reads
     * it again), delete for good removes it; many at once; a video can't come back before its project.
     */
    static void bin(Ctx ctx) {
        Path data = ctx.data;
        Path index = data.resolve("media/image-index.json");
        Set<String> start = new LinkedHashSet<>(bin().get("items").strs("id"));
        J img = ok("/api/images/code", J.obj("name", "Bin test", "svg", Fixtures.RIGGED, "tags", J.arr("thing")));
        String iid = img.str("id");
        Api.delete("/api/images/" + iid);
        check(!Files.exists(data.resolve(img.str("file"))) && !state().get("images").strs("id").contains(iid));
        List<J> now = added(start);
        check(now.size() == 1, "one new thing in the bin", now);
        J it = now.get(0);
        check(it.str("kind").equals("image") && it.str("name").equals("Bin test") && it.num("bytes") > 0 && it.get("files").contains(img.str("file")), it);
        check(Files.exists(data.resolve("work/bin").resolve(it.str("id")).resolve("files").resolve(img.str("file"))));
        check(!Text.read(index).contains(iid));
        J r = ok("/api/bin/restore", J.obj("ids", J.arr(it.str("id"))));
        check(r.get("done").is(J.arr(it.str("id"))) && !r.truthy("failed") && Files.exists(data.resolve(img.str("file"))) && added(start).isEmpty());
        check(state().get("images").strs("id").contains(iid) && Text.read(index).contains(iid));
        // a project, its video and one of its scenes: restored together in the right order (asked in any order)
        J pr = ok("/api/projects", J.obj("name", "Bin project", "topic", "t", "site", "kling", "format", "vertical"));
        J rr = newReel(pr.str("id"), "Bin video", List.of("one", "two"));
        String rid = rr.str("id"), c0 = rr.get("clips").get(0).str("id"), c1 = rr.get("clips").get(1).str("id");
        Api.delete("/api/reels/" + rid + "/clips/" + c0);
        eq(reel(rid).get("clips").strs("id"), List.of(c1));
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + pr.str("id"));
        J xs = J.obj();
        for (J x : added(start)) xs.put(x.str("kind"), x);
        check(xs.keys().equals(Set.of("clip", "video", "project")) && xs.get("project").str("name").equals("Bin project") && xs.get("video").str("name").equals("Bin video"), xs);
        r = ok("/api/bin/restore", J.obj("ids", J.arr(xs.get("video").str("id"))));   // its project is still deleted
        check(!r.truthy("done") && r.get("failed").get(0).str("error").contains("project"), r);
        r = ok("/api/bin/restore", J.obj("ids", J.arr(xs.get("clip").str("id"), xs.get("video").str("id"), xs.get("project").str("id"), "d-00000000")));
        check(r.get("done").size() == 3 && r.get("failed").strs("id").equals(List.of("d-00000000")), r);
        check(state().get("projects").strs("id").contains(pr.str("id")) && reel(rid).get("clips").strs("id").equals(List.of(c0, c1)));
        // deleted for good: gone from the bin and from the Mac
        J ins = ok("/api/instructions", J.obj("title", "Bin rule", "text", "x"));
        Api.delete("/api/instructions/" + ins.str("id"));
        Api.delete("/api/images/" + iid);
        List<String> ids = ids(added(start));
        check(ids.size() == 2);
        r = ok("/api/bin/delete", J.obj("ids", ids));
        check(r.get("done").strs().stream().sorted().toList().equals(ids.stream().sorted().toList()) && added(start).isEmpty()
                && ids.stream().noneMatch(i -> Files.exists(data.resolve("work/bin").resolve(i))) && !Files.exists(data.resolve(img.str("file"))));
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + pr.str("id"));
        ok("/api/bin/delete", J.obj("ids", new ArrayList<>(ids(added(start)))));
        check(testsupport.helpers.Http.call("POST", "/api/bin/restore", J.obj("ids", J.arr("../x"))).json().truthy("failed"));
    }

    /**
     * 2026-12-01: hashtag sets and captions have tags like other cards (lower-cased, at most 12 of 30 characters);
     * an edit without tags keeps them, [] clears them.
     */
    static void libraryTags(Ctx ctx) {
        J x = ok("/api/library", J.obj("kind", "hashtags", "name", "TEST tags", "text", "#a #b", "tags", J.arr("Nature", "reels", "nature")));
        check(x.get("tags").is(J.arr("nature", "reels")), x);
        x = ok("/api/library", J.obj("id", x.str("id"), "text", "#a #b #c"));
        check(x.get("tags").is(J.arr("nature", "reels")) && x.str("text").equals("#a #b #c"), x);
        x = ok("/api/library", J.obj("id", x.str("id"), "tags", J.arr()));
        check(!x.has("tags"), x);
        check(Calls.post("/api/library", J.obj("kind", "caption", "name", "TEST t2", "text", "hi", "tags", J.arr("x".repeat(31)))) == 400);
        Api.delete("/api/library/" + x.str("id"));
    }
}
