package pixelstudios.web.publishing;

import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Api.ok;
import java.util.List;
import java.util.Arrays;
import java.nio.file.Path;
import testsupport.helpers.standins.Mock;
import testsupport.helpers.standins.FakeOpenverse;
import testsupport.helpers.Text;
import testsupport.helpers.Steps;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Http;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.TestContext;
import testsupport.helpers.Api;

/** An answer lost at Instagram's last step; outside files only over https. Test group: lost_post_answer. */
final class LostAnswerTests {
    private LostAnswerTests() {}

    /** Save that picture while Openverse redirects its file to this address. */
    private static Http.Res save(String target) {
        String pic = FakeOpenverse.RV47;
        Mock.ovRedirect = target;
        try {
            Http.Res d = Http.call("POST", "/api/openverse/images/save", JsonValue.obj("id", pic));
            if (d.status() == 200 && d.json().truthy("existing")) {   // saved by an earlier group: out of the way, then saved again
                Api.delete("/api/images/" + d.json().get("image").str("id"));
                d = Http.call("POST", "/api/openverse/images/save", JsonValue.obj("id", pic));
            }
            return d;
        } finally {
            Mock.ovRedirect = "";
        }
    }
    /**
     * Code review 2026-12-08 #47: an answer lost at Instagram's last step says the post may be up; an open API's file
     * comes over https only (plain http only from the API's own server, as these stand-ins are) and never by a redirect
     * to this Mac; the open APIs' website links and Lottie's licence page come from their config files.
     */
    static void lostPostAnswer(TestContext ctx) {
        String acc = Steps.rvIg(ctx);
        Steps.Made made = Steps.publishVideo(ctx, "RV47 lost answer", List.of(acc), null);
        String rid = made.r().str("id");
        JsonValue rec;
        Mock.flag("ig_publish_drop", true);
        try {
            ok("/api/reels/" + rid + "/publish/instagram/" + acc + "/upload");
            rec = Api.posted(rid, "instagram", acc);
        } finally {
            Mock.flag("ig_publish_drop", false);
        }
        check(rec.str("state").equals("failed") && rec.has("error") && rec.str("error").contains("may already be up"), rec);
        Steps.drop(made.r(), made.p());
        String pic = FakeOpenverse.RV47;
        String[][] refused = {{"http://localhost:" + TestEnvironment.OV_PORT + "/files/" + pic + ".png?hop", "https"}, {"https://127.0.0.1:9/files/x.png", "this Mac"}};
        for (String[] one : refused) {
            Http.Res d = save(one[0]);
            check(d.status() == 400 && d.error().contains(one[1]), one[0], d);
        }
        Http.Res d = save("http://127.0.0.1:" + TestEnvironment.OV_PORT + "/files/" + pic + ".png?hop");   // a redirect on the API's own server is followed
        check(d.status() == 200 && !d.json().truthy("existing"), d);
        Api.delete("/api/images/" + d.json().get("image").str("id"));
        JsonValue cfg = state().get("config");
        eq(Arrays.asList(cfg.opt("openverse_site"), cfg.opt("lottie_site"), cfg.opt("commons_site"), cfg.opt("commons_videos_site")),
                List.of("https://openverse.org", "https://lottiefiles.com", "https://commons.wikimedia.org", "https://commons.wikimedia.org/wiki/Category:Videos"), cfg);
        Path oa = TestEnvironment.ROOT.resolve("user-additional-features").resolve("open apis").resolve("user-accessible-apis");
        for (String f : List.of("openverse api/user-accessible-api-functionalities/pictures/page/openverse-pictures.js",
                "lottiefiles api/user-accessible-api-functionalities/animations/page/lottiefiles-animations.js",
                "wikimedia commons api/user-accessible-api-functionalities/pictures/page/commons-pictures.js",
                "wikimedia commons api/user-accessible-api-functionalities/videos/page/commons-videos.js",
                "lottiefiles api/user-accessible-api-functionalities/animations/server/Lottie.java")) {
            Path file = oa.resolve(f);
            check(Text.search("https?://[a-z]", Text.read(file)) == null, file.getFileName());   // (config files hold outside addresses)
        }
        JsonValue hf = Text.json(TestEnvironment.ROOT.resolve("user-additional-features/locally hosted models/user-accessible-models/hyperframes-render/package.json"));
        JsonValue deps = hf.opt("dependencies");
        check(!deps.truthy() || deps.values().stream().allMatch(v -> v.str().matches("\\d+\\.\\d+\\.\\d+")), deps);   // pinned
    }
}
