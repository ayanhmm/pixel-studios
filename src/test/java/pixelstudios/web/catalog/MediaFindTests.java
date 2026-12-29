package pixelstudios.web.catalog;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import testsupport.helpers.Api;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Steps;
import testsupport.helpers.TestContext;

/**
 * (2026-12-28) The paged search of pictures and sounds, GET and POST /api/images/find and /api/audio/find: pages of
 * 40 with the total, words, tags, kind, only some ids, sorts, a tag first, ids only, other names, and what it refuses.
 * Each item is the same as the state's. Test group: media_find. How it reads words is in the unit test MediaFindTest.
 */
final class MediaFindTests {
    private MediaFindTests() {}

    private static List<String> sorted(Collection<String> xs) { return xs.stream().sorted().toList(); }

    private static JsonValue find(String list, String query) { return Api.get("/api/" + list + "/find?" + query); }

    static void mediaFind(TestContext ctx) {
        List<String> pics = new ArrayList<>(), tagged = new ArrayList<>();
        for (int i = 0; i < 45; i++) {
            String tags = i % 2 == 0 ? "&tags=mfcat" : "";
            JsonValue x = Steps.upload("/api/images/upload?name=TEST%20mf%20pic%20" + String.format("%02d", i) + tags, Steps.png(ctx.tmp().resolve("mf" + i + ".png"), i % 2 == 0 ? "red" : "blue", (10 + i) + "x10"), "mf" + i + ".png");
            pics.add(x.str("id"));
            if (i % 2 == 0) tagged.add(x.str("id"));
        }
        // ---- pages of 40, newest first as the lists are kept, with the total
        JsonValue p1 = find("images", "q=TEST%20mf"), p2 = find("images", "q=TEST%20mf&page=2");
        eq(List.of(p1.num("total"), p1.num("page"), p1.num("per"), p1.num("pages"), (long) p1.get("items").size(), (long) p2.get("items").size()), List.of(45L, 1L, 40L, 2L, 40L, 5L), "45 in two pages");
        List<String> both = new ArrayList<>(p1.get("items").strs("id"));
        both.addAll(p2.get("items").strs("id"));
        eq(sorted(both), sorted(pics), "every one, once");
        eq(both.size(), 45, "none twice");
        List<String> newest = new ArrayList<>(pics);
        java.util.Collections.reverse(newest);
        // (uploaded in the same second they keep the order they were kept in; the newest one is never after the oldest)
        check(both.indexOf(newest.get(0)) < both.indexOf(pics.get(0)), "newest first");
        eq(find("images", "q=TEST%20mf&page=3").get("items").size(), 0, "past the last page: none");
        // ---- each item as the state has it
        JsonValue one = p1.get("items").get(0), st = Api.state().get("images").byId(one.str("id"));
        eq(one, st, "an item is its page form");
        // ---- tags, words that rule out, a tag first, sorted by name, only these ids, ids only
        eq(sorted(find("images", "q=TEST%20mf&tags=mfcat&per=100").get("items").strs("id")), sorted(tagged), "with the tag");
        eq(find("images", "q=TEST%20mf%20-mfcat").num("total"), 22L, "a tag is a word too: -mfcat leaves them out");
        JsonValue first = find("images", "q=TEST%20mf&first=mfcat&per=100").get("items");
        eq(first.list().subList(0, 23).stream().allMatch(x -> x.get("tags").contains("mfcat")), true, "the tag's 23 first");
        eq(first.list().subList(23, 45).stream().noneMatch(x -> x.get("tags").contains("mfcat")), true, "then the rest");
        List<String> names = find("images", "q=TEST%20mf&sort=name&per=100").get("items").strs("name"), byName = new ArrayList<>(names);
        byName.sort(String::compareToIgnoreCase);
        eq(names, byName, "by name");
        JsonValue some = Http.call("POST", "/api/images/find", JsonValue.obj("ids", JsonValue.arr(pics.get(3), pics.get(7), "no-such-id"), "q", "TEST")).json();
        eq(sorted(some.get("items").strs("id")), sorted(List.of(pics.get(3), pics.get(7))), "only these ids (POST, for a long list)");
        JsonValue ids = find("images", "q=TEST%20mf&fields=ids&per=1000");
        eq(ids.get("items").size(), 45, "ids only, a bigger page");
        check(ids.get("items").get(0).isString(), "each is its id");
        eq(find("images", "q=TEST%20mf&kind=svg").num("total"), 0L, "kind: no drawings among them");
        eq(find("images", "q=TEST%20mf&kind=picture").num("total"), 45L, "all pictures");
        // (2026-12-29) the Library's kinds: a plain picture is flat, not 3D, a surface or a scene; several with commas
        eq(find("images", "q=TEST%20mf&kind=flat").num("total"), 45L, "kind flat: the plain pictures");
        eq(find("images", "q=TEST%20mf&kind=3d,surface,scene3d").num("total"), 0L, "none is 3D, a surface or a scene");
        eq(find("images", "q=TEST%20mf&kind=3d,flat").num("total"), 45L, "several kinds");
        // ---- other names
        check(Steps.post("/api/images/" + pics.get(5), JsonValue.obj("aliases", JsonValue.arr("मोर पंख", "peacock feather"))) == 200, "aliases kept");
        eq(find("images", "q=" + java.net.URLEncoder.encode("मोर", java.nio.charset.StandardCharsets.UTF_8)).get("items").strs("id"), List.of(pics.get(5)), "found by another name, in Hindi");
        eq(find("images", "q=peacock%20-mfcat").get("items").strs("id"), List.of(pics.get(5)), "and in English");
        // ---- sounds: kind and length
        JsonValue s1 = Steps.upload("/api/audio/upload?kind=effect&name=TEST%20mf%20short", Steps.sine(ctx.tmp().resolve("s1.mp3"), "sine=f=500:duration=0.5"), "s1.mp3");
        JsonValue s2 = Steps.upload("/api/audio/upload?kind=effect&name=TEST%20mf%20long", Steps.sine(ctx.tmp().resolve("s2.mp3"), "sine=f=500:duration=2"), "s2.mp3");
        JsonValue s3 = Steps.upload("/api/audio/upload?kind=music&name=TEST%20mf%20tune", Steps.sine(ctx.tmp().resolve("s3.mp3"), "sine=f=300:duration=1"), "s3.mp3");
        eq(find("audio", "q=TEST%20mf&kind=effect&sort=long").get("items").strs("id"), List.of(s2.str("id"), s1.str("id")), "effects, longest first");
        eq(find("audio", "q=TEST%20mf&sort=short").get("items").strs("id"), List.of(s1.str("id"), s3.str("id"), s2.str("id")), "shortest first");
        eq(find("audio", "q=TEST%20mf%20music").get("items").strs("id"), List.of(s3.str("id")), "what kind of sound it is, as a word");
        eq(find("audio", "q=TEST%20mf&per=1").get("items").get(0), Api.state().get("audio").byId(find("audio", "q=TEST%20mf&per=1").get("items").get(0).str("id")), "a sound as the state has it");
        // ---- refused
        for (String bad : List.of("images/find?per=101", "images/find?per=0", "images/find?page=0", "images/find?page=x", "images/find?kind=effect", "images/find?sort=short",
                "audio/find?sort=random", "images/find?fields=all", "audio/find?kind=svg", "images/find?q=" + "x".repeat(301)))
            eq(Http.call("GET", "/api/" + bad).status(), 400, bad);
        eq(Http.call("POST", "/api/images/find", JsonValue.obj("ids", 7)).status(), 400, "ids is a list");
        eq(Http.call("DELETE", "/api/images/find").status() == 200, false, "only asked, never deleted");
        for (String id : pics) Api.delete("/api/images/" + id);
        for (JsonValue s : List.of(s1, s2, s3)) Api.delete("/api/audio/" + s.str("id"));
    }
}
