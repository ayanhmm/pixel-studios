package pixelstudios.web.catalog;

import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Media;
import testsupport.helpers.Programs;
import testsupport.helpers.Text;

import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;

/** Part of media_details: removing backgrounds and scoring, with local models and websites, and what each works on. */
final class MediaModelChecks {
    private MediaModelChecks() {}

    /** Gives back the local models it added (the remover and the scorer). */
    static JsonValue[] removeAndScore(TestContext ctx, JsonValue base, JsonValue im, JsonValue vid) {
        String iid = im.str("id"), cutout = "/api/images/" + iid + "/cutout", score = "/api/images/" + iid + "/score";
        // Remove background with a model on this Mac: kept as a hidden picture beside it
        JsonValue cut = ok("/api/local-models", base.with("name", "Stand-in remover", "role", "cutout", "port", Programs.freePort()));
        check(Calls.post(cutout, JsonValue.obj("via", "nope")) == 400);
        JsonValue cd = ok(cutout, JsonValue.obj("via", cut.str("id")));   // (2026-12-03) kept as its variant "No background"
        JsonValue c = cd.get("image").get("variants").byId(cd.str("variant"));
        check(cd.get("image").str("id").equals(iid) && c.str("name").equals("No background") && c.get("transparent").isTrue() && c.get("cutout_by").is(cut.str("id"))
                && c.str("source").equals("background removal: Stand-in remover"), c);
        check(!state().get("images").any(x -> x.opt("parent").is(iid)));   // no separate hidden picture
        // with a website: it waits for the next picture from it, or one added by hand
        JsonValue site = state().get("sites").find(x -> x.str("kind").equals("background-removal") && x.opt("type").is("website") && !x.truthy("local"));
        JsonValue w = ok(cutout, JsonValue.obj("via", site.str("id")));
        check(w.get("waiting").isTrue() && w.str("url").startsWith("http") && w.get("image").get("cutout_wait").get("site").is(site.str("id")), w);
        Path png = ctx.tmp().resolve("md.png");
        Media.ffmpeg("-f", "lavfi", "-i", "color=c=black@0.0:s=60x60,format=rgba", "-frames:v", "1", png);
        Http.Res up = Calls.upload(cutout + "/upload", Text.bytes(png), "cut.png");
        JsonValue upv = up.status() == 200 ? up.json().get("image").get("variants").byId(up.json().str("variant")) : JsonValue.NULL;
        check(up.status() == 200 && upv.str("name").equals("No background 2") && upv.str("source").equals("background removal: " + site.str("name")), up);
        check(!Calls.image(iid).has("cutout_wait"));
        // Accuracy score: a scorer on this Mac, then a website's answer pasted in
        JsonValue sc = ok("/api/local-models", base.with("name", "Stand-in scorer", "role", "score", "port", Programs.freePort()));
        JsonValue r = ok(score, JsonValue.obj("via", sc.str("id")));
        check(r.get("score").get("score").is(0.73) && r.get("score").get("sent").is(JsonValue.obj("title", "Green field", "description", "A plain green field"))
                && r.get("score").get("output").contains("words"), r);
        JsonValue ws = state().get("sites").find(x -> x.str("kind").equals("scoring") && !x.truthy("local") && x.get("media").contains("video"));   // a scorer for videos
        String videoScore = "/api/videos/" + vid.str("id") + "/score";
        check(Calls.post(videoScore, JsonValue.obj("via", ws.str("id"))) == 400);   // paste what it said
        r = ok(videoScore, JsonValue.obj("via", ws.str("id"), "output", "CLIP score: 31.4"));
        check(r.get("score").get("score").is(31.4) && r.get("accuracy").get(0).get("by_name").is(ws.str("name")), r);
        check(Calls.post(score, JsonValue.obj("via", cut.str("id"))) == 400);   // not a scorer
        check(Calls.image(iid).get("accuracy").size() == 1);
        return new JsonValue[] {cut, sc};
    }

    /** What scorers and removers work on (Connections → Video / Image / Audio based): from the line's name, its note, or the owner's choice. */
    static void whatTheyWorkOn(JsonValue base, String iid) {
        String cutout = "/api/images/" + iid + "/cutout", score = "/api/images/" + iid + "/score";
        JsonValue sites = state().get("sites");
        JsonValue clip = media(sites, "CLIPScore"), vbench = media(sites, "VBench Leaderboard"), box = media(sites, "Audiobox Aesthetics");
        check(clip.is(JsonValue.arr("image")) && vbench.is(JsonValue.arr("video")) && box.is(JsonValue.arr("audio")), clip, vbench, box);
        check(media(sites, "Hugging Face Spaces API").is(JsonValue.arr("image", "video", "audio")) && media(sites, "remove.bg").is(JsonValue.arr("image")));
        List<JsonValue> vr = state().get("sites").filter(x -> x.str("kind").equals("background-removal") && x.get("media").is(JsonValue.arr("video")));
        check(!vr.isEmpty(), "video background removers");
        check(Calls.post(cutout, JsonValue.obj("via", vr.get(0).str("id"))) == 400);   // a video remover, not for pictures
        check(Calls.post(score, JsonValue.obj("via", named(sites, "VBench Leaderboard").str("id"), "output", "1")) == 400);   // scores videos, not pictures
        check(ok(score, JsonValue.obj("via", named(sites, "Hugging Face Spaces API").str("id"), "output", "0.5")).get("score").get("score").is(0.5));
        JsonValue own = ok("/api/sites", JsonValue.obj("name", "TEST my audio scorer (delete me)", "url", "https://example.org/score", "kind", "scoring", "media", "audio"));
        check(own.get("media").is(JsonValue.arr("audio")) && state().get("sites").byId(own.str("id")).get("media").is(JsonValue.arr("audio")));
        check(Calls.post("/api/sites", JsonValue.obj("name", "TEST bad (delete me)", "url", "https://example.org/x", "kind", "scoring", "media", "smell")) == 400);
        Api.delete("/api/sites/" + own.str("id"));
        JsonValue lmv = ok("/api/local-models", base.with("name", "Stand-in video remover", "role", "cutout", "port", Programs.freePort(), "media", JsonValue.arr("video")));
        check(lmv.get("media").is(JsonValue.arr("video")) && state().get("sites").byId(lmv.str("id")).get("media").is(JsonValue.arr("video")));
        check(Calls.post(cutout, JsonValue.obj("via", lmv.str("id"))) == 400);
        Api.delete("/api/local-models/" + lmv.str("id"));
    }

    /** The site of this name (the last one, if two share it). */
    private static JsonValue named(JsonValue sites, String name) {
        List<JsonValue> all = sites.filter(x -> x.str("name").equals(name));
        check(!all.isEmpty(), "no site " + name);
        return all.get(all.size() - 1);
    }

    private static JsonValue media(JsonValue sites, String name) { return named(sites, name).get("media"); }
}
