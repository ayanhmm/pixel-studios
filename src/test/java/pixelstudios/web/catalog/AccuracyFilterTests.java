package pixelstudios.web.catalog;

import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static testsupport.helpers.Api.get;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: accuracy_filter (2026-12-17, the owner). The sums themselves are in pixelstudios.catalog.AccuracyTest. */
final class AccuracyFilterTests {
    private AccuracyFilterTests() {}

    private static final String SQUARE = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"#c33\"/></svg>";

    private static List<String> ids(String query) {
        return get("/api/catalog/search?q=" + URLEncoder.encode("TESTacc", StandardCharsets.UTF_8) + "&kind=images&by=words&limit=50" + query)
                .get("results").list().stream().map(r -> r.str("id")).toList();
    }

    /**
     * The owner's own scores (several, 0 to 100), leaving a score out and counting it again, removing it; the Catalog search
     * keeping only items at or above an accuracy (by the average or a formula; unscored ones kept unless dropped), by source
     * tags (general names, several per item, an older single source too), and giving each result its variants' details.
     */
    static void accuracyFilter(TestContext ctx) {
        String barn = ok("/api/images/code", JsonValue.obj("name", "TESTacc red barn", "svg", SQUARE)).str("id");
        String bike = ok("/api/images/code", JsonValue.obj("name", "TESTacc red bike", "svg", SQUARE)).str("id");
        String score = "/api/images/" + barn + "/score";

        // your score: 0 to 100, several kept, newest first; the item's accuracy is their average
        check(Calls.post(score, JsonValue.obj("via", "user", "score", 140)) == 400);
        check(Calls.post(score, JsonValue.obj("via", "user", "score", 85, "note", "x".repeat(2001))) == 400);
        JsonValue first = ok(score, JsonValue.obj("via", "user", "score", 85));
        check(first.get("score").str("by").equals("user") && first.get("score").str("id").startsWith("sc") && first.get("accuracy_score").dbl() == 85, first);
        JsonValue second = ok(score, JsonValue.obj("via", "user", "score", 45, "note", "the roof is the wrong colour"));
        check(second.get("accuracy").size() == 2 && second.get("accuracy_score").dbl() == 65, second);
        String low = second.get("score").str("id"), high = first.get("score").str("id");

        // leave the low one out, then count it again; a key that isn't there, or a body without invalid, is refused
        check(Calls.post(score + "/" + low, JsonValue.obj("invalid", "yes")) == 400);
        check(Calls.post(score + "/sc-nothing", JsonValue.obj("invalid", true)) == 404);
        eq(ok(score + "/" + low, JsonValue.obj("invalid", true)).get("accuracy_score").dbl(), 85.0);
        eq(ok(score + "/" + low, JsonValue.obj("invalid", false)).get("accuracy_score").dbl(), 65.0);
        JsonValue out = ok(score + "/" + low, JsonValue.obj("invalid", true));

        // the search: at or above a minimum; unscored kept unless dropped; a formula; bad values refused in words
        check(ids("&min_accuracy=80").containsAll(List.of(barn, bike)), ids("&min_accuracy=80"), out);
        eq(ids("&min_accuracy=80&unscored=drop"), List.of(barn));
        check(!ids("&min_accuracy=90&unscored=drop").contains(barn), "below the minimum");
        check(ids("&min_accuracy=90&unscored=drop&formula=max").isEmpty(), "the low one is left out, so max is 85");
        JsonValue hit = get("/api/catalog/search?q=TESTacc%20barn&kind=images&by=words&formula=user").get("results").byId(barn);
        eq(hit.get("accuracy").dbl(), 85.0);
        for (String bad : List.of("&min_accuracy=lots", "&formula=" + URLEncoder.encode("avg +", StandardCharsets.UTF_8), "&unscored=maybe"))
            check(Http.call("GET", "/api/catalog/search?q=TESTacc&kind=images" + bad).status() == 400, bad);

        // (2026-12-18) the Library's own address answers the same as the deprecated /catalog/search one
        eq(get("/api/library/search?q=TESTacc%20barn&kind=images&by=words&formula=user").get("results").byId(barn).get("accuracy").dbl(), 85.0);
        check(Http.call("GET", "/api/library/search?q=TESTacc&kind=images&unscored=maybe").status() == 400, "library/search checks the same");

        // removing a score for good
        check(Calls.deleteStatus(score + "/sc-nothing") == 404);
        JsonValue left = ok("DELETE", score + "/" + low, null);
        check(left.get("accuracy").size() == 1 && left.get("accuracy").get(0).str("id").equals(high), left);

        // source tags: several, in general names, filterable; an older single source still counts
        JsonValue tagged = ok("/api/images/" + barn, JsonValue.obj("sources", JsonValue.arr("Commons", "my camera", "commons")));
        eq(tagged.get("sources"), JsonValue.arr("wikimedia commons", "my camera"));
        check(Calls.post("/api/images/" + barn, JsonValue.obj("sources", JsonValue.arr("y".repeat(41)))) == 400);
        ok("/api/images/" + bike, JsonValue.obj("source", "upload"));
        eq(ids("&sources=" + URLEncoder.encode("Wikimedia Commons", StandardCharsets.UTF_8)), List.of(barn));
        eq(ids("&sources=uploaded"), List.of(bike));
        JsonValue barnHit = get("/api/catalog/search?q=TESTacc%20barn&kind=images&by=words").get("results").byId(barn);
        eq(barnHit.get("sources"), JsonValue.arr("wikimedia commons", "my camera"));

        // variants: each result names its variants with their details, and the one that best matches the words
        String variants = "/api/images/" + bike + "/variants";
        JsonValue v = ok(variants, JsonValue.obj("name", "Night", "svg", SQUARE.replace("#c33", "#113")));
        ok(variants + "/" + v.get("variants").get(0).str("id"), JsonValue.obj("description", "the bike under street lights", "tags", "night, street"));
        JsonValue bikeHit = get("/api/catalog/search?q=TESTacc%20bike%20street&kind=images&by=words").get("results").byId(bike);
        check(bikeHit.get("variants").find(x -> x.str("name").equals("Night")).str("description").contains("street lights")
                && bikeHit.get("variant").str("name").equals("Night"), bikeHit);
    }
}
