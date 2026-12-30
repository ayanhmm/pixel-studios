package pixelstudios.web.voices;

import testsupport.helpers.Api;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.TestContext;

import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: deliveries (Catalog → Audio → Dialogue delivery; a project's and a video's own; what a scene picks). */
final class DeliveriesTests {
    private DeliveriesTests() {}

    private static int post(String path, JsonValue body) { return Http.call("POST", path, body).status(); }

    /** 2026-12-29: the emotion table became a Library of deliveries, each with a description; old names and numbers stay. */
    static void deliveries(TestContext ctx) {
        JsonValue all = state().get("voice_emotions"), sad = all.get("sad");
        check(sad.dbl("speed") == 0.86 && sad.dbl("pitch") == -1.5 && sad.dbl("pause") == 0.6 && !sad.str("description").isBlank() && sad.opt("builtin").isTrue(), sad);   // as in the old table
        check(all.has("warm") && all.has("surprised") && all.has("frightened"), all);
        JsonValue sung = all.get("singing ballad");   // 2026-12-30: written for models that take directions; the sound is left alone
        check(sung.dbl("speed") == 1 && sung.dbl("pitch") == 0 && sung.str("id").equals("dl-singing-ballad") && all.has("singing theatre") && !all.get("neutral").str("description").isBlank(), sung);
        JsonValue mine = ok("/api/deliveries", JsonValue.obj("name", "Test Hush", "description", "Very quiet.", "pitch", -1, "tags", "quiet"));
        String id = mine.str("id");
        check(mine.str("name").equals("test hush") && mine.dbl("pause") == 0.25 && state().get("voice_emotions").has("test hush"), mine);
        for (JsonValue bad : List.of(JsonValue.obj("name", ""), JsonValue.obj("name", "9x"), JsonValue.obj("name", "happy"), JsonValue.obj("name", "test x", "speed", 9), JsonValue.obj("name", "test x", "wings", 2),
                JsonValue.obj("name", "test x", "description", "x".repeat(301)), JsonValue.obj("id", "dl-sad", "pitch", 1), JsonValue.obj("id", "nope")))
            check(post("/api/deliveries", bad) == 400, bad);
        // a project chooses some ({} = as in the Library) and changes one; an old table (numbers, no description) is still good
        String pid = ok("/api/projects", JsonValue.obj("name", "TEST deliveries", "topic", "t", "site", "kling", "format", "vertical")).str("id");
        ok("/api/projects", JsonValue.obj("id", pid, "emotions", JsonValue.obj("test hush", JsonValue.obj(), "sad", JsonValue.obj("pitch", -3))));
        JsonValue chosen = Api.project(pid).get("emotions");
        check(chosen.get("sad").dbl("pitch") == -3 && !chosen.get("sad").has("speed") && !chosen.get("test hush").has("pitch"), chosen);   // the rest follows the Library
        check(post("/api/projects", JsonValue.obj("id", pid, "emotions", JsonValue.obj("sad", JsonValue.obj("pitch", 20)))) == 400);
        // a video's own, and in its document
        String rid = Api.newReel(pid, "TEST deliveries v", List.of("a")).str("id"), cid = reel(rid).get("clips").get(0).str("id"), clip = "/api/reels/" + rid + "/clips/" + cid;
        ok("/api/reels/" + rid, JsonValue.obj("voice_style", "expressive", "emotions", JsonValue.obj("sad", JsonValue.obj("description", "Only here."))));
        check(reel(rid).get("emotions").get("sad").str("description").equals("Only here."));
        check(Api.get("/api/reels/" + rid + "/export").get("emotions").get("sad").str("description").equals("Only here."));
        // a name that isn't one of them is said, since it is spoken as neutral
        ok(clip, JsonValue.obj("narration", "One. Two.", "emotion", "test hush", "lines", JsonValue.arr(JsonValue.obj("text", "One.", "emotion", "wobbly"), JsonValue.obj("text", "Two."))));
        JsonValue said = Api.get("/api/reels/" + rid + "/warnings").get("warnings");
        check(said.any(w -> w.str("kind").equals("Dialogue delivery") && w.str("text").contains("wobbly")) && !said.any(w -> w.str("text").contains("test hush")), said);
        // a scene's own version (2026-12-30): only what differs is kept, and it goes with the document
        ok(clip, JsonValue.obj("emotions", JsonValue.obj("sad", JsonValue.obj("pitch", -4), "happy", JsonValue.obj())));
        JsonValue own = reel(rid).get("clips").get(0).get("emotions");
        check(own.get("sad").dbl("pitch") == -4 && !own.get("sad").has("speed") && !own.has("happy"), own);
        check(post(clip, JsonValue.obj("emotions", JsonValue.obj("sad", JsonValue.obj("pitch", 20)))) == 400);
        check(Api.get("/api/reels/" + rid + "/export").get("scenes").get(0).get("emotions").get("sad").dbl("pitch") == -4);
        ok(clip, JsonValue.obj("emotions", JsonValue.obj()));
        check(!reel(rid).get("clips").get(0).has("emotions"));
        // in use: its name stays and it can't be deleted; its words can change
        check(post("/api/deliveries", JsonValue.obj("id", id, "name", "test other")) == 400 && Http.call("DELETE", "/api/deliveries/" + id).status() == 400);
        eq(ok("/api/deliveries", JsonValue.obj("id", id, "description", "Quieter still.")).str("description"), "Quieter still.");
        ok(clip, JsonValue.obj("emotion", "", "lines", JsonValue.of(null)));
        ok("/api/projects", JsonValue.obj("id", pid, "emotions", JsonValue.obj()));
        check(!Api.project(pid).has("emotions") && Http.call("DELETE", "/api/deliveries/" + id).status() == 200 && !state().get("voice_emotions").has("test hush"));
        check(Http.call("DELETE", "/api/deliveries/dl-sad").status() == 400);
        JsonValue gone = Api.get("/api/bin").get("items").find(x -> x.get("meta").opt("id").is(id));   // and back from Recently deleted
        ok("/api/bin/restore", JsonValue.obj("ids", JsonValue.arr(gone.get("id"))));
        check(state().get("voice_emotions").get("test hush").str("description").equals("Quieter still."));
        ok("/api/deliveries", JsonValue.obj("id", id, "name", "test other"));   // free: a new name is fine
    }
}
