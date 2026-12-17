package pixelstudios.web.catalog;

import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;

import java.util.List;

import static testsupport.helpers.Api.get;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;

/** Test group: search_sources. The studio's one search across every source ({@code /api/search}), by words here. */
final class SearchSourcesChecks {
    private SearchSourcesChecks() {}

    static void searchSources(TestContext ctx) {
        JsonValue list = get("/api/search/sources");
        List<String> ids = list.get("sources").strs("id");
        check(ids.containsAll(List.of("images", "audio", "videos", "projects", "reels", "movements", "poses", "aspects",
                "templates", "blocks", "instructions", "styles", "guides")), ids);
        check(list.get("sources").all(s -> !s.get("fields").is(JsonValue.arr()) && s.get("indexed").isFalse()), "with no embedder nothing is indexed");
        // an instruction is found by a word in its text, by words, with a way to fetch it
        ok("/api/instructions", JsonValue.obj("title", "Quokka rule", "text", "Always show a smiling quokka in the corner."));
        JsonValue r = get("/api/search?source=instructions&q=quokka");
        JsonValue hit = r.get("results").get(0);
        check(hit.str("source").equals("instructions") && hit.str("name").equals("Quokka rule") && hit.str("by").equals("words"), r);
        // words left out and words that must not be there
        check(get("/api/search?source=instructions&q=quokka%20-smiling").get("results").size() == 0);
        check(get("/api/search?source=instructions,guides&q=zzqqxx").get("results").size() == 0);
        // asking by meaning with no embedder says so and still answers by words
        JsonValue m = get("/api/search?source=instructions&q=quokka&by=meaning");
        check(m.get("results").size() >= 1 && m.str("note").length() > 0, m);
        // bad asks
        check(Http.call("GET", "/api/search?source=nope&q=x").status() == 400);
        check(Http.call("GET", "/api/search?q=x&by=sound").status() == 400);
        check(Http.call("GET", "/api/search?q=x&limit=0").status() == 400);
        check(Http.call("GET", "/api/search?q=x&limit=51").status() == 400);
        check(Http.call("GET", "/api/search?q=" + "a".repeat(1001)).status() == 400);   // a search is at most 1000 characters
        // every source at once answers, and the limit holds
        check(get("/api/search?q=a&limit=3").get("results").size() <= 3);
    }
}
