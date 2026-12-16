package addontests.semanticsearch;

import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.Fixtures;
import testsupport.helpers.Http;
import testsupport.helpers.J;
import testsupport.helpers.Media;
import testsupport.helpers.Proc;
import testsupport.helpers.Steps;
import testsupport.helpers.Text;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.waitFor;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: semantic_search. */
final class SemanticSearchTests {
    private SemanticSearchTests() {}

    private static final String INDEX = "/api/semantic-index";

    private static String q(String s) { return URLEncoder.encode(s, StandardCharsets.UTF_8); }

    private static J search(String words, String more) { return Api.get("/api/catalog/search?q=" + q(words) + more); }

    private static List<String> ids(J answer) { return answer.get("results").strs("id"); }

    /** The results that are this test's own items, in their order (other groups leave items in the same studio). */
    private static List<String> mine(J answer, J... items) {
        List<String> own = java.util.Arrays.stream(items).map(x -> x.str("id")).toList();
        return ids(answer).stream().filter(own::contains).toList();
    }

    private static J hit(J answer, J item) { return answer.get("results").find(r -> r.str("id").equals(item.str("id"))); }

    /** Waits until every Catalog item is read into the index. */
    private static J indexed() {
        return waitFor(() -> {
            J s = Api.get(INDEX);
            return s.num("total") > 0 && s.num("indexed") == s.num("total") && !s.truthy("syncing") ? s : null;
        }, "the index to catch up", 60);
    }

    /**
     * The semantic search add-on (2026-12-13, owner): one Catalog search by words without an embedder, then a stand-in
     * embedder (a local model with the role embedder) chosen in Connections → AI agents → Semantic index; everything read
     * once, search by meaning closest first with close matches marked and the kind of list kept apart, an edit reading only
     * that item again, a delete dropping it, Rebuild, bad settings refused, a broken embedder falling back to words, and
     * the index kept in user-data/semantic-index, apart from user-data/models.
     */
    static void semanticSearch(Ctx ctx) throws Exception {
        // Pictures and sounds with words that mean the same thing as the searches below, without sharing them
        Path pic = ctx.tmp().resolve("blue.png");
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=blue:s=120x90", "-frames:v", "1", pic);
        J sea = Api.okRaw("/api/images/upload?name=" + q("TEST Seaside"), pic);
        ok("/api/images/" + sea.str("id"), J.obj("description", "ocean waves on a beach"));
        J dog = Api.okRaw("/api/images/upload?name=" + q("TEST Pet"), pic);
        ok("/api/images/" + dog.str("id"), J.obj("description", "a puppy in the garden"));
        J town = Api.okRaw("/api/images/upload?name=" + q("TEST Downtown"), pic);
        ok("/api/images/" + town.str("id"), J.obj("description", "street traffic at night"));
        Path tone = Steps.sine(ctx.tmp().resolve("tone.mp3"), "sine=f=330:duration=0.4");
        J storm = Steps.upload("/api/audio/upload?kind=effect&name=" + q("TEST Weather"), tone, "tone.mp3");
        ok("/api/audio/" + storm.str("id"), J.obj("description", "thunder and rain"));

        // No embedder yet: by words, with a note saying why; the tab answers and says it isn't ready
        J s0 = Api.get(INDEX);
        check(!s0.truthy("ready") && s0.str("provider").isEmpty() && s0.get("embedders").size() == 0, s0);
        J w = search("dog", "&by=meaning");
        check(w.is("by", "words") && w.is("meaning", "no-embedder") && !w.str("note").isEmpty() && !ids(w).contains(dog.str("id")), w);
        J byName = search("seaside", "");
        check(byName.is("by", "words") && mine(byName, sea, dog, town, storm).equals(List.of(sea.str("id"))), byName);
        J notWord = search("TEST", "&kind=images");
        check(ids(notWord).containsAll(List.of(sea.str("id"), dog.str("id"))) && !ids(notWord).contains(storm.str("id")), notWord);
        check(!ids(search("TEST -puppy", "&kind=images")).contains(dog.str("id")), "-word leaves it out");
        for (String bad : List.of("&kind=fonts", "&by=feel", "&limit=0", "&limit=500"))
            eq(Http.call("GET", "/api/catalog/search?q=x" + bad).status(), 400, bad);

        // A stand-in embedder, as a local model with the role embedder, kept in user-data/models
        Path folder = ctx.data.resolve("models").resolve("fake-embed");
        Text.write(folder.resolve("serve.py"), Fixtures.fakeEmbedder());
        String python = Proc.must("python3", "-c", "import sys; print(sys.executable)").stdout().strip();
        J emb = ok("/api/local-models", J.obj("name", "TEST embedder", "role", "embedder", "type", "service", "start", python + " serve.py --port {port}",
                "port", Proc.freePort(), "health", "/health", "idle_minutes", 10, "start_timeout", 30, "folder", "fake-embed"));
        String eid = emb.str("id");
        J tested = ok("/api/local-models/" + eid + "/test");
        check(tested.truthy("ok") && tested.str("message").contains("apple"), tested);
        J s1 = Api.get(INDEX);
        check(s1.get("embedders").strs("id").contains(eid) && !s1.truthy("ready"), s1);

        // Bad settings are refused; choosing the embedder reads everything once
        Steps.refused(INDEX, List.of(J.obj("provider", "no-such"), J.obj("provider", 3), J.obj("min_score", 2), J.obj("close_score", -1),
                J.obj("min_score", 0.9, "close_score", 0.5), J.obj("colour", "red")));
        J set = ok(INDEX, J.obj("provider", eid));
        check(set.truthy("ready") && set.is("provider", eid) && set.str("provider_name").equals("TEST embedder"), set);
        J done = indexed();
        check(done.num("dims") == 64 && done.get("by_kind").get("images").num("indexed") >= 3 && done.get("last_sync").num("added") == done.num("total"), done);
        check(Files.isDirectory(ctx.data.resolve("semantic-index")) && !Files.exists(ctx.data.resolve("models").resolve("semantic-index")), "the index sits apart from the models");

        // By meaning: words it never saw find the item that means the same, closest first and marked close
        J m = search("the sea", "&by=meaning");
        check(m.is("by", "meaning") && !m.has("note") && mine(m, sea, dog, town, storm).equals(List.of(sea.str("id"))) && hit(m, sea).truthy("close"), m);
        check(hit(m, sea).is("type", "picture") && hit(m, sea).is("kind", "images"), m);
        J dogs = search("dog", "&by=meaning");
        check(mine(dogs, sea, dog, town, storm).equals(List.of(dog.str("id"))), dogs);
        J rain = search("a storm", "&by=meaning&kind=audio");
        check(mine(rain, sea, dog, town, storm).equals(List.of(storm.str("id"))) && hit(rain, storm).is("type", "sound effect") && rain.get("results").all(r -> r.is("kind", "audio")), rain);
        check(!ids(search("a storm", "&by=meaning&kind=images")).contains(storm.str("id")), "the kind of list is kept apart");
        J scores = search("ocean beach", "&by=meaning");
        double first = scores.get("results").get(0).dbl("score");
        check(scores.get("results").all(r -> r.dbl("score") <= first && r.dbl("score") >= 0.3), scores);
        J tagged = search("the sea", "&by=meaning&tags=nothing-has-this");
        check(ids(tagged).isEmpty(), tagged);

        // An edit reads only that item again; a delete drops it from the index and the results
        ok("/api/images/" + town.str("id"), J.obj("description", "a kitten asleep"));
        J afterEdit = waitFor(() -> { J s = Api.get(INDEX); return s.get("last_sync").num("changed") == 1 && s.num("indexed") == s.num("total") ? s : null; }, "the edit to be read", 30);
        check(afterEdit.get("last_sync").num("added") == 0 && afterEdit.get("last_sync").num("removed") == 0, afterEdit);
        check(mine(search("cat", "&by=meaning"), sea, dog, town, storm).equals(List.of(town.str("id"))), "the edited description is what's searched");
        Api.delete("/api/images/" + dog.str("id"));
        check(!ids(search("dog", "&by=meaning")).contains(dog.str("id")), "a deleted picture isn't found");
        J afterDelete = waitFor(() -> { J s = Api.get(INDEX); return s.get("last_sync").num("removed") == 1 ? s : null; }, "the delete to be dropped", 30);
        check(afterDelete.num("indexed") == afterDelete.num("total"), afterDelete);

        choices(sea, town, storm);

        // A close match score of 1 marks nothing close; Rebuild reads everything again
        ok(INDEX, J.obj("close_score", 1.0));
        check(!hit(search("the sea", "&by=meaning"), sea).truthy("close"), "nothing is close at 1");
        ok(INDEX, J.obj("close_score", 0.75));
        Steps.refused(INDEX, List.of(J.obj("min_score", 0.9)));   // sent alone, held against the saved close score
        check(Api.get(INDEX).dbl("min_score") == 0.3, "a refused setting changes nothing");
        J rb = ok(INDEX + "/rebuild");
        check(rb.num("indexed") == 0, rb);
        J again = indexed();
        check(again.get("last_sync").num("added") == again.num("total"), again);

        // The embedder breaks: the search still answers, by words, saying so
        J broke = search("FAIL sea", "&by=meaning");
        check(broke.is("by", "words") && broke.is("meaning", "failed") && !broke.str("note").isEmpty(), broke);

        // Off again: by words, the index file kept for next time
        J off = ok(INDEX, J.obj("provider", ""));
        check(!off.truthy("ready"), off);
        check(search("the sea", "&by=meaning").is("meaning", "no-embedder"), "off means by words");
        ok("/api/local-models/" + eid + "/stop");
        Api.delete("/api/local-models/" + eid);
        for (J x : List.of(sea, town)) Api.delete("/api/images/" + x.str("id"));
        Api.delete("/api/audio/" + storm.str("id"));
    }

    /** (2026-12-16, owner) Choosing what it reads: sources (the Catalog's three on to begin with) and, in each, fields. */
    private static void choices(J sea, J town, J storm) {
        J srcs = Api.get(INDEX).get("sources");
        check(srcs.byId("images").truthy("on") && srcs.byId("audio").truthy("on") && !srcs.byId("instructions").truthy("on") && !srcs.byId("guides").truthy("on")
                && srcs.byId("images").get("fields").is(srcs.byId("images").get("all_fields").strs("id")), srcs);
        Steps.refused(INDEX, List.of(J.obj("sources", 3), J.obj("sources", J.obj("nope", J.obj("on", true))), J.obj("sources", J.obj("images", 3)),
                J.obj("sources", J.obj("images", J.obj("on", "yes"))), J.obj("sources", J.obj("images", J.obj("fields", J.arr()))),
                J.obj("sources", J.obj("images", J.obj("fields", J.arr("colour")))), J.obj("sources", J.obj("images", J.obj("size", 1)))));
        // an instruction: by words while its source is off, by meaning once it is on
        J rule = ok("/api/instructions", J.obj("title", "TEST Shore rule", "text", "Open with the waves on the coast."));
        J off = Api.get("/api/search?source=instructions&by=meaning&q=" + q("the sea"));
        check(!off.get("results").strs("name").contains("TEST Shore rule") && off.str("note").contains("instructions"), off);
        J on = ok(INDEX, J.obj("sources", J.obj("instructions", J.obj("on", true))));
        check(on.get("sources").byId("instructions").truthy("on") && on.get("sources").byId("images").truthy("on"), "one source turned on, the others as they were");
        waitFor(() -> { J i = Api.get(INDEX).get("sources").byId("instructions"); return i.num("total") >= 1 && i.num("indexed") == i.num("total") ? i : null; }, "the instructions to be read", 30);
        J found = Api.get("/api/search?source=instructions&q=" + q("the sea"));
        check(found.get("results").get(0).is("name", "TEST Shore rule") && found.get("results").get(0).is("by", "meaning"), found);
        check(Api.get("/api/search/sources").get("sources").byId("instructions").truthy("indexed"), "the studio's list says it is read");
        // only names read: a picture's description no longer finds it by meaning
        ok(INDEX, J.obj("sources", J.obj("images", J.obj("fields", J.arr("name")))));
        waitFor(() -> { J i = Api.get(INDEX).get("sources").byId("images"); return i.get("fields").is(List.of("name")) && i.num("indexed") == i.num("total") ? i : null; }, "the names to be read", 30);
        check(!ids(search("the sea", "&by=meaning&kind=images")).contains(sea.str("id")), "only the name is read");
        J all = ok(INDEX, J.obj("sources", J.obj("images", J.obj("fields", Api.get(INDEX).get("sources").byId("images").get("all_fields").strs("id")))));
        check(all.get("sources").byId("images").get("fields").size() == all.get("sources").byId("images").get("all_fields").size(), all);
        // a list left out: the Catalog's search goes by words and says why; an instruction turned off is dropped
        ok(INDEX, J.obj("sources", J.obj("audio", J.obj("on", false), "instructions", J.obj("on", false))));
        J words = search("a storm", "&by=meaning&kind=audio");
        check(words.is("by", "words") && words.is("meaning", "not-indexed"), words);
        J dropped = waitFor(() -> { J s = Api.get(INDEX); return s.get("last_sync").num("removed") >= 2 ? s : null; }, "the sources turned off to be dropped", 30);
        check(dropped.get("sources").byId("audio").num("indexed") == 0, dropped);
        ok(INDEX, J.obj("sources", J.obj("audio", J.obj("on", true))));
        indexed();
        check(mine(search("a storm", "&by=meaning&kind=audio"), sea, town, storm).equals(List.of(storm.str("id"))), "back on, found by meaning again");
        Api.delete("/api/instructions/" + rule.str("id"));
    }
}
