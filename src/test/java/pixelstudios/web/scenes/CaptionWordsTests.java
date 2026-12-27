package pixelstudios.web.scenes;

import testsupport.helpers.Api;
import pixelstudios.web.catalog.Calls;
import testsupport.helpers.JsonValue;
import testsupport.helpers.TestContext;

import static testsupport.helpers.Api.get;
import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: caption_words. Captions of a scene's own: its narration is set aside, and comes back (2026-12-27). */
final class CaptionWordsTests {
    private CaptionWordsTests() {}

    static void captionWords(TestContext ctx) {
        String pid = ok("/api/projects", JsonValue.obj("name", "Captions", "site", "kling")).str("id");
        String rid = ok("/api/reels", JsonValue.obj("project_id", pid, "title", "Captions", "prompts", JsonValue.arr(JsonValue.obj("visual", "a hill", "narration", "He climbs.")))).str("id");
        String cid = clip(rid).str("id"), at = "/api/reels/" + rid + "/clips/" + cid;
        ok(at, JsonValue.obj("lines", JsonValue.arr(JsonValue.obj("text", "He climbs.", "emotion", "calm"))));

        ok(at, JsonValue.obj("caption_text", "Up, up, up", "narration", null));
        JsonValue own = clip(rid);
        eq(own.str("caption_text"), "Up, up, up");
        check(!own.has("narration") && !own.has("lines"), own);
        eq(own.get("narration_kept").str("narration"), "He climbs.");
        ok(at, JsonValue.obj("caption_text", "Higher"));   // other words: what waits still waits
        eq(clip(rid).get("narration_kept").str("narration"), "He climbs.");
        check(get(at + "/template-spec").get("scene").str("caption_text").equals("Higher"), "the scene's instructions say its captions");

        ok(at, JsonValue.obj("caption_text", null));   // back to the narration
        JsonValue back = clip(rid);
        eq(back.str("narration"), "He climbs.");
        check(back.get("lines").size() == 1 && !back.has("narration_kept") && !back.has("caption_text"), back);

        ok(at, JsonValue.obj("caption_text", "Up", "narration", null));
        ok(at, JsonValue.obj("narration", "New words."));   // written since: they win
        ok(at, JsonValue.obj("caption_text", null));
        eq(clip(rid).str("narration"), "New words.");
        check(!clip(rid).has("narration_kept"), clip(rid));

        ok(at, JsonValue.obj("caption_text", "Beside it"));   // without emptying the narration (an agent's choice)
        eq(clip(rid).str("narration"), "New words.");
        check(Calls.post(at, JsonValue.obj("caption_text", "x".repeat(1001))) == 400, "at most 1,000 characters");
        Api.delete("/api/reels/" + rid);
        Api.delete("/api/projects/" + pid);
    }

    private static JsonValue clip(String rid) { return reel(rid).get("clips").get(0); }
}
