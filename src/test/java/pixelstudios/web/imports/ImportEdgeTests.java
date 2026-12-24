package pixelstudios.web.imports;

import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Api.reel;
import static testsupport.helpers.Api.ok;
import java.util.List;
import java.util.ArrayList;
import java.nio.file.Path;
import testsupport.helpers.Text;
import testsupport.helpers.Steps;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Http;
import testsupport.helpers.TestContext;
import testsupport.helpers.Api;

/** A file's own settings, sound names in Hindi, many video cards. Test groups: import_own_settings, import_hindi_names, import_many_video_cards. */
final class ImportEdgeTests {
    private ImportEdgeTests() {}

    /**
     * Code review 2026-12-08 #24: an import's check sees the file's own video settings (here its Components →
     * Elements), as the import puts them on before the scenes: no "isn't one of this video's ready elements" for them.
     */
    static void importOwnSettings(TestContext ctx) {
        String sq = "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"#39c\"/></svg>";
        JsonValue b = ok("/api/images/code", JsonValue.obj("name", "TEST rv24 leaf", "svg", sq, "tags", "thing"));
        JsonValue pr = Steps.project("TEST rv24", "template", "story-card");
        JsonValue r = Api.newReel(pr.str("id"), "TEST rv24 v", List.of("a"));
        String imp = "/api/reels/" + r.str("id") + "/import";
        try {
            JsonValue doc = JsonValue.obj("elements", JsonValue.arr(JsonValue.obj("name", "Leaves", "element", "el-drift", "image", b.str("id"))),
                    "scenes", JsonValue.arr(JsonValue.obj("id", r.get("clips").get(0).str("id"), "elements", JsonValue.arr(JsonValue.obj("element", "el-drift", "image", b.str("id"))))));
            JsonValue chk = ok(imp, JsonValue.obj("doc", doc));
            check(chk.get("issues").filter(i -> i.str("id").contains(".elements[")).isEmpty(), chk.get("issues"));
            ok(imp, JsonValue.obj("doc", doc, "apply", true));
            JsonValue els = reel(r.str("id")).get("clips").get(0).opt("elements");
            eq(els.truthy() ? els.map(e -> e.str("element")) : List.of(), List.of("el-drift"));
        } finally {
            Steps.drop(r, pr);
            Api.delete("/api/images/" + b.str("id"));
        }
    }
    /**
     * 2026-12-24: a document's own picture with the name of one of its project's is the one its scenes mean, in the check
     * as in the import (the check looked at the project's, and said a scene's variants would be left out). And an element
     * without its action says what is missing.
     */
    static void importSameName(TestContext ctx) {
        JsonValue b = ok("/api/images/code", JsonValue.obj("name", "TEST same name", "svg", "<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 10 10\"><rect width=\"10\" height=\"10\" fill=\"#39c\"/></svg>", "tags", "character"));
        JsonValue pr = Steps.project("TEST same name");
        ok("/api/projects/" + pr.str("id") + "/images", JsonValue.obj("kind", "character", "name", "Karna"));
        JsonValue r = Api.newReel(pr.str("id"), "TEST same name v", List.of("a"));
        try {
            JsonValue doc = JsonValue.obj("images", JsonValue.arr(JsonValue.obj("name", "Karna", "kind", "character", "picture", b.str("id"))),
                    "scenes", JsonValue.arr(JsonValue.obj("id", r.get("clips").get(0).str("id"),
                            "images", JsonValue.obj("characters", JsonValue.arr("Karna"), "variants", JsonValue.obj("characters.0", JsonValue.obj("use", "Not there"))),
                            "elements", JsonValue.arr(JsonValue.obj("name", "Leaves")))));
            String said = ok("/api/reels/" + r.str("id") + "/import", JsonValue.obj("doc", doc)).get("issues").toString();
            check(said.contains("has no variant") && !said.contains("has no picture from your images"), said);
            check(said.contains("doesn't say its") && !said.contains("“null”"), said);
        } finally {
            Steps.drop(r, pr);
            Api.delete("/api/images/" + b.str("id"));
        }
    }
    private static JsonValue track(String name) { return JsonValue.obj("doc", JsonValue.obj("audio", JsonValue.obj("tracks", JsonValue.arr(JsonValue.obj("track", name))))); }
    /**
     * Code review 2026-12-08 #25: a sound named in Hindi isn't taken for another with no Latin letters (every such name
     * came out empty, so they all matched).
     */
    static void importHindiNames(TestContext ctx) {
        Path wav = Steps.sine(ctx.tmp().resolve("rv25.wav"), "sine=f=300:duration=0.5");
        JsonValue a = Steps.send("/api/audio/upload?kind=music&name=" + Text.quote("बारिश"), Text.bytes(wav), "rv25.wav").json();
        String aid = Steps.under(a, "audio").str("id");
        JsonValue pr = Steps.project("TEST rv25");
        JsonValue r = Api.newReel(pr.str("id"), "TEST rv25 v", List.of("a"));
        String imp = "/api/reels/" + r.str("id") + "/import";
        try {
            JsonValue chk = ok(imp, track("महल"));
            check(chk.get("issues").any(i -> (i.has("message") ? i.str("message") : i.toString()).contains("महल")), chk);
            JsonValue chk2 = ok(imp, track("बारिश"));
            check(chk2.get("issues").filter(i -> i.str("id").contains("tracks")).isEmpty(), chk2.get("issues"));
        } finally {
            Steps.drop(r, pr);
            Http.call("DELETE", "/api/audio/" + aid);
        }
    }
    /**
     * Code review 2026-12-08 #26: an import with more than 40 video cards keeps the first 40 (with a note) and the
     * rest of the video's settings; it used to lose them all.
     */
    static void importManyVideoCards(TestContext ctx) {
        JsonValue pr = Steps.project("TEST rv26");
        JsonValue r = Api.newReel(pr.str("id"), "TEST rv26 v", List.of("a"));
        String imp = "/api/reels/" + r.str("id") + "/import";
        try {
            List<JsonValue> cards = new ArrayList<>();
            for (int i = 0; i < 41; i++) cards.add(JsonValue.obj("name", "Card " + i));
            JsonValue doc = JsonValue.obj("title", "TEST rv26 imported", "videos", cards);
            JsonValue chk = ok(imp, JsonValue.obj("doc", doc));
            check(chk.get("issues").any(i -> i.str("id").equals("videos.max")), chk.get("issues"));
            ok(imp, JsonValue.obj("doc", doc, "apply", true));
            JsonValue rr = reel(r.str("id"));
            check(rr.str("title").equals("TEST rv26 imported") && rr.get("videos").size() == 40, rr.str("title"), rr.get("videos").size());
        } finally {
            Steps.drop(r, pr);
        }
    }
}
