package addontests.semanticsearch;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Fixtures;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Programs;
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

    private static JsonValue search(String words, String more) { return Api.get("/api/catalog/search?q=" + q(words) + more); }

    private static List<String> ids(JsonValue answer) { return answer.get("results").strs("id"); }

    /** The results that are this test's own items, in their order (other groups leave items in the same studio). */
    private static List<String> mine(JsonValue answer, JsonValue... items) {
        List<String> own = java.util.Arrays.stream(items).map(x -> x.str("id")).toList();
        return ids(answer).stream().filter(own::contains).toList();
    }

    private static JsonValue hit(JsonValue answer, JsonValue item) { return answer.get("results").find(r -> r.str("id").equals(item.str("id"))); }

    /** Waits until every Catalog item is read into the index. */
    private static JsonValue indexed() {
        return waitFor(() -> {
            JsonValue s = Api.get(INDEX);
            return s.num("total") > 0 && s.num("indexed") == s.num("total") && !s.truthy("syncing") ? s : null;
        }, "the index to catch up", 60);
    }

    /**
     * The semantic search add-on (2026-12-13, owner): one Catalog search by words without an embedder, then a stand-in
     * embedder (a local model with the role embedder) chosen in Site Settings → Semantic index; everything read
     * once, search by meaning closest first with close matches marked and the kind of list kept apart, an edit waiting in
     * the to-do list and read by the next search (only that item), a delete dropping it, Rebuild, bad settings refused, a broken embedder falling back to words, and
     * the index kept in user-data/semantic-index, apart from user-data/models.
     */
    static void semanticSearch(TestContext ctx) throws Exception {
        // Pictures and sounds with words that mean the same thing as the searches below, without sharing them
        Path pic = ctx.tmp().resolve("blue.png");
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=blue:s=120x90", "-frames:v", "1", pic);
        JsonValue sea = Api.okRaw("/api/images/upload?name=" + q("TEST Seaside"), pic);
        ok("/api/images/" + sea.str("id"), JsonValue.obj("description", "ocean waves on a beach"));
        JsonValue dog = Api.okRaw("/api/images/upload?name=" + q("TEST Pet"), pic);
        ok("/api/images/" + dog.str("id"), JsonValue.obj("description", "a puppy in the garden"));
        JsonValue town = Api.okRaw("/api/images/upload?name=" + q("TEST Downtown"), pic);
        ok("/api/images/" + town.str("id"), JsonValue.obj("description", "street traffic at night"));
        Path tone = Steps.sine(ctx.tmp().resolve("tone.mp3"), "sine=f=330:duration=0.4");
        JsonValue storm = Steps.upload("/api/audio/upload?kind=effect&name=" + q("TEST Weather"), tone, "tone.mp3");
        ok("/api/audio/" + storm.str("id"), JsonValue.obj("description", "thunder and rain"));

        // No embedder yet: by words, with a note saying why; the tab answers and says it isn't ready
        JsonValue s0 = Api.get(INDEX);
        check(!s0.truthy("ready") && s0.str("provider").isEmpty() && s0.get("embedders").size() == 0, s0);
        JsonValue w = search("dog", "&by=meaning");
        check(w.is("by", "words") && w.is("meaning", "no-embedder") && !w.str("note").isEmpty() && !ids(w).contains(dog.str("id")), w);
        JsonValue byName = search("seaside", "");
        check(byName.is("by", "words") && mine(byName, sea, dog, town, storm).equals(List.of(sea.str("id"))), byName);
        JsonValue notWord = search("TEST", "&kind=images");
        check(ids(notWord).containsAll(List.of(sea.str("id"), dog.str("id"))) && !ids(notWord).contains(storm.str("id")), notWord);
        check(!ids(search("TEST -puppy", "&kind=images")).contains(dog.str("id")), "-word leaves it out");
        for (String bad : List.of("&kind=fonts", "&by=feel", "&limit=0", "&limit=500"))
            eq(Http.call("GET", "/api/catalog/search?q=x" + bad).status(), 400, bad);

        // A stand-in embedder, as a local model with the role embedder, kept in user-data/models
        Path folder = ctx.data.resolve("models").resolve("fake-embed");
        Text.write(folder.resolve("serve.py"), Fixtures.fakeEmbedder());
        String python = Programs.must("python3", "-c", "import sys; print(sys.executable)").stdout().strip();
        JsonValue emb = ok("/api/local-models", JsonValue.obj("name", "TEST embedder", "role", "embedder", "type", "service", "start", python + " serve.py --port {port}",
                "port", Programs.freePort(), "health", "/health", "idle_minutes", 10, "start_timeout", 30, "folder", "fake-embed"));
        String eid = emb.str("id");
        JsonValue tested = ok("/api/local-models/" + eid + "/test");
        check(tested.truthy("ok") && tested.str("message").contains("apple"), tested);
        JsonValue s1 = Api.get(INDEX);
        check(s1.get("embedders").strs("id").contains(eid) && !s1.truthy("ready"), s1);

        // Bad settings are refused; choosing the embedder reads everything once
        Steps.refused(INDEX, List.of(JsonValue.obj("provider", "no-such"), JsonValue.obj("provider", 3), JsonValue.obj("min_score", 2), JsonValue.obj("close_score", -1),
                JsonValue.obj("min_score", 0.9, "close_score", 0.5), JsonValue.obj("colour", "red")));
        JsonValue set = ok(INDEX, JsonValue.obj("provider", eid));
        check(set.truthy("ready") && set.is("provider", eid) && set.str("provider_name").equals("TEST embedder"), set);
        JsonValue done = indexed();
        check(done.num("dims") == 64 && done.get("by_kind").get("images").num("indexed") >= 3 && done.get("last_sync").num("added") == done.num("total"), done);
        check(Files.isDirectory(ctx.data.resolve("semantic-index")) && !Files.exists(ctx.data.resolve("models").resolve("semantic-index")), "the index sits apart from the models");

        // By meaning: words it never saw find the item that means the same, closest first and marked close
        JsonValue m = search("the sea", "&by=meaning");
        check(m.is("by", "meaning") && !m.has("note") && mine(m, sea, dog, town, storm).equals(List.of(sea.str("id"))) && hit(m, sea).truthy("close"), m);
        check(hit(m, sea).is("type", "picture") && hit(m, sea).is("kind", "images"), m);
        JsonValue dogs = search("dog", "&by=meaning");
        check(mine(dogs, sea, dog, town, storm).equals(List.of(dog.str("id"))), dogs);
        JsonValue rain = search("a storm", "&by=meaning&kind=audio");
        check(mine(rain, sea, dog, town, storm).equals(List.of(storm.str("id"))) && hit(rain, storm).is("type", "sound effect") && rain.get("results").all(r -> r.is("kind", "audio")), rain);
        check(!ids(search("a storm", "&by=meaning&kind=images")).contains(storm.str("id")), "the kind of list is kept apart");
        JsonValue scores = search("ocean beach", "&by=meaning");
        double first = scores.get("results").get(0).dbl("score");
        check(scores.get("results").all(r -> r.dbl("score") <= first && r.dbl("score") >= 0.3), scores);
        JsonValue tagged = search("the sea", "&by=meaning&tags=nothing-has-this");
        check(ids(tagged).isEmpty(), tagged);

        // An edit reads only that item again; a delete drops it from the index and the results
        // (2026-12-29) one edit waits in the to-do list (no model is woken for it) and is read by the next search
        ok("/api/images/" + town.str("id"), JsonValue.obj("description", "a kitten asleep"));
        JsonValue waits = Api.get(INDEX);
        check(waits.num("waiting") >= 1 && waits.get("sources").byId("images").num("waiting") >= 1, waits);
        check(mine(search("cat", "&by=meaning"), sea, dog, town, storm).equals(List.of(town.str("id"))), "the edited description is what's searched");
        JsonValue afterEdit = Api.get(INDEX);
        check(afterEdit.get("last_sync").num("changed") == 1 && afterEdit.get("last_sync").num("added") == 0 && afterEdit.get("last_sync").num("removed") == 0
                && afterEdit.num("waiting") == 0 && afterEdit.num("indexed") == afterEdit.num("total"), afterEdit);
        Api.delete("/api/images/" + dog.str("id"));
        check(!ids(search("dog", "&by=meaning")).contains(dog.str("id")), "a deleted picture isn't found");
        JsonValue afterDelete = Api.get(INDEX);
        check(afterDelete.get("last_sync").num("removed") == 1 && afterDelete.num("indexed") == afterDelete.num("total"), afterDelete);

        choices(sea, town, storm);

        // A close match score of 1 marks nothing close; Rebuild reads everything again
        ok(INDEX, JsonValue.obj("close_score", 1.0));
        check(!hit(search("the sea", "&by=meaning"), sea).truthy("close"), "nothing is close at 1");
        ok(INDEX, JsonValue.obj("close_score", 0.75));
        Steps.refused(INDEX, List.of(JsonValue.obj("min_score", 0.9)));   // sent alone, held against the saved close score
        check(Api.get(INDEX).dbl("min_score") == 0.3, "a refused setting changes nothing");
        JsonValue rb = ok(INDEX + "/rebuild");
        check(rb.num("indexed") == 0, rb);
        JsonValue again = indexed();
        check(again.get("last_sync").num("added") == again.num("total"), again);

        // The embedder breaks: the search still answers, by words, saying so
        JsonValue broke = search("FAIL sea", "&by=meaning");
        check(broke.is("by", "words") && broke.is("meaning", "failed") && !broke.str("note").isEmpty(), broke);

        // Off again: by words, the index file kept for next time
        JsonValue off = ok(INDEX, JsonValue.obj("provider", ""));
        check(!off.truthy("ready"), off);
        check(search("the sea", "&by=meaning").is("meaning", "no-embedder"), "off means by words");
        ok("/api/local-models/" + eid + "/stop");
        Api.delete("/api/local-models/" + eid);
        for (JsonValue x : List.of(sea, town)) Api.delete("/api/images/" + x.str("id"));
        Api.delete("/api/audio/" + storm.str("id"));
    }

    /** (2026-12-16, owner) Choosing what it reads: sources (the Catalog's three on to begin with) and, in each, fields. */
    private static void choices(JsonValue sea, JsonValue town, JsonValue storm) {
        JsonValue srcs = Api.get(INDEX).get("sources");
        check(srcs.byId("images").truthy("on") && srcs.byId("audio").truthy("on") && !srcs.byId("instructions").truthy("on") && !srcs.byId("guides").truthy("on")
                && srcs.byId("images").get("fields").is(srcs.byId("images").get("all_fields").strs("id")), srcs);
        Steps.refused(INDEX, List.of(JsonValue.obj("sources", 3), JsonValue.obj("sources", JsonValue.obj("nope", JsonValue.obj("on", true))), JsonValue.obj("sources", JsonValue.obj("images", 3)),
                JsonValue.obj("sources", JsonValue.obj("images", JsonValue.obj("on", "yes"))), JsonValue.obj("sources", JsonValue.obj("images", JsonValue.obj("fields", JsonValue.arr()))),
                JsonValue.obj("sources", JsonValue.obj("images", JsonValue.obj("fields", JsonValue.arr("colour")))), JsonValue.obj("sources", JsonValue.obj("images", JsonValue.obj("size", 1)))));
        // an instruction: by words while its source is off, by meaning once it is on
        JsonValue rule = ok("/api/instructions", JsonValue.obj("title", "TEST Shore rule", "text", "Open with the waves on the coast."));
        JsonValue off = Api.get("/api/search?source=instructions&by=meaning&q=" + q("the sea"));
        check(!off.get("results").strs("name").contains("TEST Shore rule") && off.str("note").contains("instructions"), off);
        JsonValue on = ok(INDEX, JsonValue.obj("sources", JsonValue.obj("instructions", JsonValue.obj("on", true))));
        check(on.get("sources").byId("instructions").truthy("on") && on.get("sources").byId("images").truthy("on"), "one source turned on, the others as they were");
        waitFor(() -> { JsonValue i = Api.get(INDEX).get("sources").byId("instructions"); return i.num("total") >= 1 && i.num("indexed") == i.num("total") ? i : null; }, "the instructions to be read", 30);
        JsonValue found = Api.get("/api/search?source=instructions&q=" + q("the sea"));
        check(found.get("results").get(0).is("name", "TEST Shore rule") && found.get("results").get(0).is("by", "meaning"), found);
        check(Api.get("/api/search/sources").get("sources").byId("instructions").truthy("indexed"), "the studio's list says it is read");
        // only names read: a picture's description no longer finds it by meaning
        ok(INDEX, JsonValue.obj("sources", JsonValue.obj("images", JsonValue.obj("fields", JsonValue.arr("name")))));
        waitFor(() -> { JsonValue i = Api.get(INDEX).get("sources").byId("images"); return i.get("fields").is(List.of("name")) && i.num("indexed") == i.num("total") ? i : null; }, "the names to be read", 30);
        check(!ids(search("the sea", "&by=meaning&kind=images")).contains(sea.str("id")), "only the name is read");
        JsonValue all = ok(INDEX, JsonValue.obj("sources", JsonValue.obj("images", JsonValue.obj("fields", Api.get(INDEX).get("sources").byId("images").get("all_fields").strs("id")))));
        check(all.get("sources").byId("images").get("fields").size() == all.get("sources").byId("images").get("all_fields").size(), all);
        // a list left out: the Catalog's search goes by words and says why; an instruction turned off is dropped
        ok(INDEX, JsonValue.obj("sources", JsonValue.obj("audio", JsonValue.obj("on", false), "instructions", JsonValue.obj("on", false))));
        JsonValue words = search("a storm", "&by=meaning&kind=audio");
        check(words.is("by", "words") && words.is("meaning", "not-indexed"), words);
        JsonValue dropped = Api.get(INDEX);
        check(dropped.get("sources").byId("audio").num("indexed") == 0 && dropped.get("sources").byId("instructions").num("indexed") == 0, dropped);
        ok(INDEX, JsonValue.obj("sources", JsonValue.obj("audio", JsonValue.obj("on", true))));
        indexed();
        check(mine(search("a storm", "&by=meaning&kind=audio"), sea, town, storm).equals(List.of(storm.str("id"))), "back on, found by meaning again");
        Api.delete("/api/instructions/" + rule.str("id"));
    }
}
