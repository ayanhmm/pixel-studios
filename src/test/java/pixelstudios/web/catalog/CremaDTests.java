package pixelstudios.web.catalog;

import testsupport.helpers.Api;
import testsupport.helpers.JsonValue;
import testsupport.helpers.TestContext;
import testsupport.helpers.Text;
import testsupport.helpers.standins.FakeCremaD;

import java.util.List;

import static testsupport.helpers.Api.get;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: cremad (2026-12-31). */
final class CremaDTests {
    private CremaDTests() {}

    private static String last() { return FakeCremaD.SEEN.get(FakeCremaD.SEEN.size() - 1); }

    /** CREMA-D: found by emotion, the clearest first; a sleeping search is asked again, then said plainly; saved once, with its licence and credit. */
    static void cremad(TestContext ctx) {
        searching();
        saving();
        JsonValue site = state().get("sites").byId("crema-d");
        check(site.str("kind").equals("audio") && site.str("type").equals("api"), site);
    }

    private static void searching() {
        for (String bad : List.of("", "emotion=bored", "emotion=sad&gender=robot", "emotion=sad&strength=lots", "emotion=sad&q=" + Text.quote("x%\" OR 1=1")))
            check(Calls.getStatus("/api/crema-d/search?" + bad) == 400, bad);
        JsonValue d = get("/api/crema-d/search?emotion=sad&gender=female&strength=60&page=2&q=" + Text.quote("o'clock"));
        check(last().contains("where=\"sad\">=0.6 AND \"gender\"='Female' AND \"transcription\" ILIKE '%o''clock%'") && last().contains("orderby=\"sad\" DESC") && last().contains("offset=20"), last());
        check(d.num("count") == 41 && d.num("pages") == 3 && d.num("page") == 2, d);
        JsonValue x = d.get("results").get(0);
        check(x.str("id").equals(FakeCremaD.SAD) && x.str("title").equals("Sad woman, actor 1004") && x.num("rating") == 95 && x.str("text").contains("alarm clock") && x.truthy("safe"), x);
        FakeCremaD.asleep = 1;
        eq(get("/api/crema-d/search?emotion=angry").get("results").strs("id"), List.of(FakeCremaD.ANGRY));   // woke up on the second ask
        FakeCremaD.asleep = 2;
        check(Calls.getStatus("/api/crema-d/search?emotion=angry") == 502);
        FakeCremaD.asleep = 0;
    }

    private static void saving() {
        for (String bad : List.of("", "../../etc", "1004_IWL_SAD_XX' OR 1=1")) check(Calls.post("/api/crema-d/save", JsonValue.obj("id", bad)) == 400, bad);
        check(Calls.post("/api/crema-d/save", JsonValue.obj("id", "1004_ZZZ_SAD_XX")) == 404);
        JsonValue s = ok("/api/crema-d/save", JsonValue.obj("id", FakeCremaD.SAD, "emotion", "sad")), a = s.get("audio");
        check(!s.truthy("existing") && a.str("kind").equals("voice") && a.str("source").equals("crema-d") && a.str("license").equals("odbl") && a.str("emotion").equals("sad") && a.dbl("duration") > 1.5, s);
        check(a.str("credit").contains("CREMA-D") && a.str("credit").contains(FakeCremaD.SAD) && a.str("description").contains("alarm clock") && a.get("tags").contains("emotion recording"), a);
        check(Calls.getStatus("/" + Text.quote(a.str("url"))) == 200);
        check(ok("/api/crema-d/save", JsonValue.obj("id", FakeCremaD.SAD)).truthy("existing"));   // once only
        Api.delete("/api/audio/" + a.str("id"));
    }
}
