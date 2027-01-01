package pixelstudios.web.connections;

import testsupport.helpers.Api;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Steps;
import testsupport.helpers.TestContext;
import testsupport.helpers.Text;
import testsupport.helpers.standins.FakeGemini;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Test group online_models (2027-01-01, the owner: a voice provider with a key of its own): connecting Google Gemini's voices, trying
 * one, a scene spoken with them, what is said when Google refuses, and that the key never comes back out.
 */
final class OnlineModelsTests {
    private OnlineModelsTests() {}

    private static final String FROM = "gemini-voices", ID = "online-gemini-voices", ALL = "/api/online-models", ONE = ALL + "/" + ID, TRY = ALL + "/try";

    static void onlineModels(TestContext ctx) throws IOException {
        offered();
        connecting(ctx);
        try {
            trying();
            inScenes();
            changing(ctx);
        } finally {
            FakeGemini.limit = ""; FakeGemini.once = ""; FakeGemini.silent = false;
            if (mine().truthy()) ok("DELETE", ONE, null);
        }
        check(!mine().truthy() && !Text.read(keysFile(ctx)).contains("TEST-gemini") && !Text.read(keysFile(ctx)).contains("online-models/" + FROM), "the key is still there");
        eq(Steps.post(ONE, JsonValue.obj("model", "x")), 404);
        OwnOnlineModelsTests.run(ctx);   // (2027-01-01) "Any other online model"
        CompanyModelsTests.run(ctx);   // (2027-01-01) the new online models, one per company
    }

    /** (2027-01-01) Every connection's key is in the studio's one keys file: this one under online-models/gemini-voices. */
    private static Path keysFile(TestContext ctx) { return ctx.data.resolve("keys/keys.json"); }

    private static JsonValue mine() { return state().get("local_models").findOrNull(m -> m.is("id", ID)); }

    private static void offered() {
        JsonValue d = state().get("config").get("online_models").byId(FROM);
        check(d.get("voices").size() == 30 && d.get("voices").get(0).str().equals("Kore") && d.is("show_in", "audio") && !d.truthy("connected"), d);
        check(!mine().truthy());
    }

    private static void connecting(TestContext ctx) throws IOException {
        Steps.refused(ALL, List.of(JsonValue.obj(), JsonValue.obj("from", "nope", "key", "x"), JsonValue.obj("from", FROM), JsonValue.obj("from", FROM, "key", "two words"),
                JsonValue.obj("from", FROM, "key", "k".repeat(401)), JsonValue.obj("from", FROM, "key", "a\nb: c")));
        // a key typed in the pop-up is tried without being kept
        check(ok(TRY, JsonValue.obj("from", FROM, "key", FakeGemini.KEY, "text", "Hi")).str("audio").startsWith("data:audio/wav;base64,UklG"));
        check(!mine().truthy() && (!Files.exists(keysFile(ctx)) || !Text.read(keysFile(ctx)).contains(FakeGemini.KEY)), "trying kept the key");
        String since = "/api/outline?since=" + (long) Api.get("/api/outline").dbl("rev");
        JsonValue m = ok(ALL, JsonValue.obj("from", FROM, "key", " " + FakeGemini.KEY + " "));
        check(m.is("id", ID) && m.truthy("online") && m.truthy("has_key") && m.is("model", "gemini-3.8-flash-tts") && m.is("role", "voice") && m.get("acting").truthy("directions"), m);
        check(!Api.get(since).truthy("same"), "an open page isn't told there is a new model");
        eq(Steps.post(ALL, JsonValue.obj("from", FROM, "key", "another")), 409);
        check(!m.toString().contains(FakeGemini.KEY) && !state().toString().contains(FakeGemini.KEY), "the key came back out");
        Path keys = keysFile(ctx);
        check(Text.json(keys).is("online-models/" + FROM, FakeGemini.KEY) && !Files.exists(ctx.data.resolve("online-models/keys.json")), Text.json(keys).keys());
        if (keys.getFileSystem().supportedFileAttributeViews().contains("posix")) eq(PosixFilePermissions.toString(Files.getPosixFilePermissions(keys)), "rw-------");
        check(state().get("config").get("online_models").byId(FROM).truthy("connected"));
    }

    private static String refusal(JsonValue body) {
        Http.Res r = Http.call("POST", TRY, body.with("from", FROM));
        check(r.status() >= 400 && !r.text().contains("TEST-gemini-key") && !r.text().contains("WRONG-key"), r.text());
        return r.json().str("error");
    }

    private static void trying() {
        ok(TRY, JsonValue.obj("from", FROM, "text", "Who is there? <sigh>", "style", "frightened", "voice", "Sulafat", "model", "gemini-3.8-flash-lite-tts"));
        JsonValue q = FakeGemini.last(), words = q.get("input").get(0).get("content").get(0);
        check(q.is("model", "gemini-3.8-flash-lite-tts") && !q.truthy("store") && q.has("store") && q.get("generation_config").get("speech_config").get(0).is("voice", "Sulafat"), q);
        check(words.is("text", "Who is there? <sigh>") && words.get("annotations").get(0).is("style", "frightened") && words.get("annotations").get(0).is("type", "speech_metadata"), q);
        int before = FakeGemini.SEEN.size();
        for (JsonValue bad : List.of(JsonValue.obj("text", " "), JsonValue.obj("text", "x".repeat(5001)), JsonValue.obj("text", "Hi", "voice", "hi_meera"), JsonValue.obj("text", "Hi", "style", "s".repeat(301)))) refusal(bad);
        eq(FakeGemini.SEEN.size(), before);   // nothing was sent
        check(refusal(JsonValue.obj("text", "Hi", "key", "WRONG-key")).startsWith("Google didn't accept the key."));
        FakeGemini.limit = "You exceeded your current quota.";
        String said = refusal(JsonValue.obj("text", "Hi"));
        check(said.startsWith("Google's limit for this key is reached.") && said.contains("exceeded your current quota"), said);
        FakeGemini.limit = "Please retry in 3600.5s.";
        before = FakeGemini.SEEN.size();
        refusal(JsonValue.obj("text", "Hi"));
        eq(FakeGemini.SEEN.size(), before + 1);   // an hour isn't waited out
        FakeGemini.limit = "";
        FakeGemini.once = "Please retry in 0.2s.";
        ok(TRY, JsonValue.obj("from", FROM, "text", "Hi"));   // a moment is
        FakeGemini.silent = true;
        check(refusal(JsonValue.obj("text", "Hi")).startsWith("Google answered without a sound."));
        FakeGemini.silent = false;
    }

    /** A scene spoken with it: each line a request, its direction the style; only where it was picked. */
    private static void inScenes() {
        JsonValue p = Steps.project("TEST online voices"), r = Api.newReel(p.str("id"), "TEST online voices v", List.of("a"));
        String clip = "/api/reels/" + r.str("id") + "/clips/" + r.get("clips").get(0).str("id");
        try {
            ok(clip, JsonValue.obj("lines", JsonValue.arr(JsonValue.obj("text", "First line", "direction", "whispering"), JsonValue.obj("text", "Second line"))));
            int before = FakeGemini.SEEN.size();
            Http.call("POST", clip + "/voice", JsonValue.obj());   // no model picked: this Mac's first, or none
            eq(FakeGemini.SEEN.size(), before);
            ok("/api/projects", JsonValue.obj("id", p.str("id"), "voice_model", ID, "voices", JsonValue.arr(JsonValue.obj("name", "Teller", "voice", "Charon", "default", true))));
            JsonValue v = ok(clip + "/voice", JsonValue.obj()).get("voice");
            check(v.dbl("duration") > 2, v);
            List<JsonValue> asked = List.copyOf(FakeGemini.SEEN.subList(before, FakeGemini.SEEN.size()));
            eq(asked.size(), 2, asked);
            JsonValue one = asked.get(0).get("input").get(0).get("content").get(0);
            check(one.is("text", "First line") && one.get("annotations").get(0).is("style", "whispering") && asked.get(0).get("generation_config").get("speech_config").get(0).is("voice", "Charon"), asked);
            FakeGemini.limit = "You exceeded your current quota.";
            ok(clip, JsonValue.obj("lines", JsonValue.arr(JsonValue.obj("text", "Another line"))));
            Http.Res bad = Http.call("POST", clip + "/voice", JsonValue.obj());
            check(bad.status() == 502 && bad.text().contains("limit for this key is reached"), bad.text());
            FakeGemini.limit = "";
        } finally { Steps.drop(r, p); }
    }

    private static void changing(TestContext ctx) {
        Steps.refused(ONE, List.of(JsonValue.obj("key", ""), JsonValue.obj("key", "two words"), JsonValue.obj("usage_notes", 5)));
        check(ok(ONE, JsonValue.obj("model", "gemini-3.8-flash-lite-tts", "usage_notes", "Mine")).is("model", "gemini-3.8-flash-lite-tts"));
        check(mine().is("usage_notes", "Mine") && mine().truthy("usage_notes_own"), mine());
        ok(ONE, JsonValue.obj("usage_notes", null));
        check(mine().str("usage_notes").contains("How to say it"), mine());
        ok(ONE, JsonValue.obj("key", FakeGemini.OTHER_KEY));
        String kept = Text.read(keysFile(ctx));
        check(kept.contains(FakeGemini.OTHER_KEY) && !kept.contains(FakeGemini.KEY));
    }
}
