package pixelstudios.web.catalog;

import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Api.ok;
import java.util.Map;
import java.nio.file.Path;
import java.nio.file.Files;
import testsupport.helpers.Steps;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Http;
import testsupport.helpers.TestContext;
import testsupport.helpers.Api;

/** Deleting a picture or sound that is in use or being worked on; names in Recently deleted. Test groups: delete_in_use, delete_while_processing, idea_bin_name. */
final class DeletingTests {
    private DeletingTests() {}

    /** Refused because the video uses it. */
    private static void inUse(String path) { inUse(path, 400); }
    /** (2026-12-24, owner) a picture or sound answers 409 with a warning ("Delete it anyway?"); a variant still 400. */
    private static void inUse(String path, int status) {
        Http.Res d = Http.call("DELETE", path);
        check(d.status() == status && d.error().contains("TEST rv10 v"), d);
        if (status == 409) check(d.error().endsWith("Delete it anyway?"), d);
    }
    /**
     * Code review 2026-12-08 #10: a Catalog sound or picture (or a variant) that something uses can't be deleted; the
     * answer says where it's used. Once nothing uses it, it can.
     */
    static void deleteInUse(TestContext ctx) {
        Path wav = Steps.sine(ctx.tmp().resolve("rv10.wav"), "sine=f=440:duration=0.5");
        JsonValue a = Steps.upload("/api/audio/upload?kind=effect&name=TEST%20rv10%20ding", wav, "rv10.wav");
        String aid = Steps.under(a, "audio").str("id");
        String sq = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"#3c9\"/></svg>";
        JsonValue im = ok("/api/images/code", JsonValue.obj("name", "TEST rv10 pic", "svg", sq, "tags", "thing"));
        String iid = im.str("id");
        JsonValue var = ok("/api/images/" + iid + "/variants", JsonValue.obj("name", "Other", "svg", sq.replace("#3c9", "#93c")));
        String vid = var.get("variants").find(v -> v.str("name").equals("Other")).str("id");
        JsonValue p = Steps.project("TEST rv10");
        JsonValue r = Api.newReel(p.str("id"), "TEST rv10 v");
        String rid = r.str("id");
        try {
            ok("/api/reels/" + rid, JsonValue.obj("audios", JsonValue.arr(aid)));
            inUse("/api/audio/" + aid, 409);
            JsonValue card = ok("/api/reels/" + rid + "/images", JsonValue.obj("kind", "thing", "name", "rv10 thing"));
            ok("/api/reels/" + rid + "/images/" + card.str("id") + "/image?from_image=" + iid, JsonValue.obj());
            inUse("/api/images/" + iid, 409);
            ok("/api/reels/" + rid + "/images/" + card.str("id") + "/image?from_image=" + iid + "&variant=" + vid, JsonValue.obj());   // the card shows that variant
            inUse("/api/images/" + iid + "/variants/" + vid);
            // "Delete it anyway": it goes to Recently deleted and the video's card and sound simply go back to having none
            eq(Http.call("DELETE", "/api/audio/" + aid + "?force=1").status(), 200);
            check(!Api.reel(rid).toString().contains(aid), "the sound is off the video");
            eq(Http.call("DELETE", "/api/images/" + iid + "?force=1").status(), 200);
            check(!Api.reel(rid).toString().contains(iid), "the picture is off the card");
            check(!Steps.ids(state().get("images")).contains(iid), "and gone from the Catalog");
        } finally {
            Steps.drop(r, p);
        }
        eq(Http.call("DELETE", "/api/audio/" + aid).status(), 404, "already deleted above");
        eq(Http.call("DELETE", "/api/images/" + iid).status(), 404, "already deleted above");
    }
    /** What a slow call gave: the picture, the answer, and the stand-in model. */
    private record Raced(JsonValue im, Http.Res answer, JsonValue model) {}
    /** Start a slow call to a stand-in (it waits while models/<folder>/slow exists), delete the picture meanwhile. */
    private static Raced slowRace(TestContext ctx, String role, String path) {
        Steps.Model stand = Steps.standIn(ctx, "rv11-" + role, role);
        Path pic = Steps.png(ctx.tmp().resolve("rv11.png"), "green", "200x200");
        JsonValue im = Steps.under(Steps.upload("/api/images/upload?name=TEST%20rv11", pic, "rv11.png"), "image");
        String iid = im.str("id");
        Path slow = testsupport.helpers.Text.write(stand.folder().resolve("slow"), "x");
        var call = new Steps.Background<>(() -> Http.send(testsupport.helpers.TestEnvironment.B + path.replace("{id}", iid), "POST",
                JsonValue.obj("via", stand.m().str("id")).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8),
                Map.of("Content-Type", "application/json"), 60));
        Api.sleep(2.5);
        Api.delete("/api/images/" + iid);
        call.join(60);
        Steps.unlink(slow);
        return new Raced(im, call.result(), stand.m());
    }
    /**
     * Code review 2026-12-08 #11: a picture deleted while its background is being removed, or while it's scored, isn't
     * written back (409), and stays deleted.
     */
    static void deleteWhileProcessing(TestContext ctx) {
        String[][] runs = {{"cutout", "/api/images/{id}/cutout"}, {"score", "/api/images/{id}/score"}};
        for (String[] run : runs) {
            String role = run[0];
            Raced got = slowRace(ctx, role, run[1]);
            String iid = got.im().str("id");
            eq(got.answer().status(), 409, role, got.answer());
            check(!Steps.ids(state().get("images")).contains(iid), role);
            check(!Files.exists(ctx.data.resolve("media").resolve("images").resolve(iid + ".json")), role);
            JsonValue it = Steps.binItem(x -> x.get("meta").opt("id").is(iid));
            if (it.truthy()) {
                Steps.restore(it.str("id"));
                Api.delete("/api/images/" + iid);
            }
            Api.delete("/api/local-models/" + got.model().str("id"));
        }
    }
    /** (code review 2026-12-08 #51) A name cut to length never ends half-way through an emoji: an idea's bin name. */
    static void ideaBinName(TestContext ctx) {
        JsonValue a = ok("/api/ideas", JsonValue.obj("title", "x".repeat(79) + "🐆 tail", "text", "words"));
        Api.delete("/api/ideas/" + a.str("id"));
        JsonValue item = Api.get("/api/bin").get("items").find(x -> x.get("meta").opt("id").is(a.str("id")));
        eq(item.str("name"), "x".repeat(79) + "…", item.str("name").chars().mapToObj(Integer::toHexString).toList());
    }
}
