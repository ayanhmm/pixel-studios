package pixelstudios.web.connections;

import testsupport.helpers.Api;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Steps;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Text;
import testsupport.helpers.standins.FakeOnline;

import java.nio.file.Path;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/**
 * Part of test group online_models (2027-01-01, the owner: "Any other online model", at a web address, with your key): the form's
 * checks, Test before Add, each role through both request formats, a scene spoken with one, and that the key goes only to the
 * address it was typed for.
 */
final class OwnOnlineModelsTests {
    private OwnOnlineModelsTests() {}

    private static final String ALL = "/api/online-models", TRY = ALL + "/try", AT = "http://127.0.0.1:" + TestEnvironment.ONLINE_PORT;

    static void run(TestContext ctx) {
        offered();
        refused();
        String id = adding(ctx);
        try {
            eachRole();
            inScenes(id);
            changing(ctx, id);
        } finally {
            FakeOnline.noWords = false;
            for (JsonValue m : state().get("local_models").list()) if (m.truthy("own")) ok("DELETE", ALL + "/" + m.str("id"), null);
        }
        check(!Text.read(keys(ctx)).contains("TEST-own") && !Text.read(keys(ctx)).contains("online-models/own-"), "a key is still there");
    }

    private static Path keys(TestContext ctx) { return ctx.data.resolve("keys/keys.json"); }

    private static JsonValue own(String role, String address, String format, Object... more) {
        JsonValue o = JsonValue.obj("name", "TEST own " + role, "role", role, "address", address, "model", "test-model", "format", format);
        for (int i = 0; i + 1 < more.length; i += 2) o = o.with(String.valueOf(more[i]), more[i + 1]);
        return o;
    }

    private static JsonValue voice() { return own("voice", AT + "/v1", "openai", "voices", "alloy, verse"); }

    private static void offered() {
        JsonValue c = state().get("config").get("own_online_models");
        check(c.get("formats").byId("openai").get("roles").any(r -> r.is("voice")) && c.get("formats").byId("studio").truthy(), c);
        check(c.get("roles").byId("cutout").is("show_in", "background-removal") && c.get("roles").byId("voice").str("name").length() > 3, c);
    }

    private static String error(String path, JsonValue body) {
        Http.Res r = Http.call("POST", path, body);
        check(r.status() >= 400 && !r.text().contains(FakeOnline.KEY) && !r.text().contains("WRONG-own"), r.text());
        return r.json().str("error");
    }

    private static void refused() {
        int before = FakeOnline.SEEN.size();
        for (JsonValue bad : List.of(voice().with("name", ""), voice().with("address", "http://example.com/v1"), voice().with("address", "ftp://x.example.com"),
                voice().with("address", "https://me:pw@x.example.com"), voice().with("address", "https://x.example.com/v1?key=1"), voice().with("voices", " "),
                voice().with("role", "music"), own("cutout", AT + "/v1", "openai"), voice().with("format", "nope"), voice().with("model", "two words")))
            check(!error(TRY, JsonValue.obj("own", bad, "key", FakeOnline.KEY)).isEmpty());
        check(error(TRY, JsonValue.obj("own", voice())).startsWith("Paste your key"));
        eq(FakeOnline.SEEN.size(), before);   // nothing was sent
        check(error(TRY, JsonValue.obj("own", voice(), "key", "WRONG-own-key")).contains("didn't accept the key"));
        // a redirect isn't followed: the key goes to the typed address only
        long there = FakeOnline.seen("/v1/audio/speech");
        check(error(TRY, JsonValue.obj("own", voice().with("address", AT + "/moved"), "key", FakeOnline.KEY)).contains("somewhere else"));
        eq(FakeOnline.seen("/v1/audio/speech"), there);
        eq(Steps.post(ALL, JsonValue.obj("own", voice())), 400);
    }

    private static String adding(TestContext ctx) {
        JsonValue t = ok(TRY, JsonValue.obj("own", voice(), "key", FakeOnline.KEY, "text", "A test line"));
        check(t.str("audio").startsWith("data:audio/wav;base64,UklG"), t);
        JsonValue q = FakeOnline.last();
        check(q.is("path", "/v1/audio/speech") && q.is("auth", "Bearer " + FakeOnline.KEY) && q.get("body").is("input", "A test line") && q.get("body").is("voice", "alloy") && q.get("body").is("model", "test-model"), q);
        check(!state().get("local_models").any(m -> m.truthy("own")), "testing kept it");
        JsonValue m = ok(ALL, JsonValue.obj("own", voice(), "key", " " + FakeOnline.KEY + " "));
        String id = m.str("id");
        check(id.startsWith("online-own-") && m.truthy("own") && m.truthy("has_key") && m.is("role", "voice") && m.is("show_in", "audio") && m.get("voices").size() == 2 && m.is("company", "127.0.0.1"), m);
        eq(Steps.post(ALL, JsonValue.obj("own", voice(), "key", FakeOnline.KEY)), 409);   // the same name again
        check(!state().toString().contains(FakeOnline.KEY), "the key came back out");
        check(Text.json(keys(ctx)).is("online-models/" + m.str("from"), FakeOnline.KEY), Text.json(keys(ctx)).keys());
        return id;
    }

    /** One small request of each role, through "works like OpenAI" and "works like a model on this Mac". */
    private static void eachRole() {
        check(ok(TRY, JsonValue.obj("own", own("image", AT + "/v1", "openai"), "key", FakeOnline.KEY)).str("image").startsWith("data:image/png;base64,"));
        check(FakeOnline.last().get("body").is("size", "512x512") && FakeOnline.last().get("body").is("response_format", "b64_json"), FakeOnline.last());
        check(ok(TRY, JsonValue.obj("own", own("embedder", AT + "/v1", "openai"), "key", FakeOnline.KEY)).str("said").contains("3 numbers"));
        check(ok(TRY, JsonValue.obj("own", own("score", AT + "/v1", "openai"), "key", FakeOnline.KEY)).str("said").contains("82"));
        check(ok(TRY, JsonValue.obj("own", own("timing", AT + "/v1", "openai"), "key", FakeOnline.KEY)).str("said").contains("1 words"));
        String form = FakeOnline.last().str("body");
        check(form.contains("name=\"timestamp_granularities[]\"") && form.contains("verbose_json") && form.contains("name=\"file\""), form);
        FakeOnline.noWords = true;
        check(error(TRY, JsonValue.obj("own", own("timing", AT + "/v1", "openai"), "key", FakeOnline.KEY)).contains("without word timings"));
        FakeOnline.noWords = false;
        check(ok(TRY, JsonValue.obj("own", own("cutout", AT + "/studio", "studio"), "key", FakeOnline.KEY)).str("image").startsWith("data:image/png;base64,"));
        check(FakeOnline.last().is("path", "/studio/cutout") && FakeOnline.last().is("auth", "Bearer " + FakeOnline.KEY), FakeOnline.last());
        check(ok(TRY, JsonValue.obj("own", own("score", AT + "/studio", "studio"), "key", FakeOnline.KEY)).str("said").contains("70"));
        check(!FakeOnline.last().get("body").has("file"), "a path on this Mac was sent");
    }

    /** A scene spoken with it: its line, its direction as instructions, the voice card's voice. */
    private static void inScenes(String id) {
        JsonValue p = Steps.project("TEST own online voices"), r = Api.newReel(p.str("id"), "TEST own online voices v", List.of("a"));
        String clip = "/api/reels/" + r.str("id") + "/clips/" + r.get("clips").get(0).str("id");
        try {
            ok(clip, JsonValue.obj("lines", JsonValue.arr(JsonValue.obj("text", "First line", "direction", "whispering"))));
            ok("/api/projects", JsonValue.obj("id", p.str("id"), "voice_model", id, "voices", JsonValue.arr(JsonValue.obj("name", "Teller", "voice", "verse", "default", true))));
            long before = FakeOnline.seen("/v1/audio/speech");
            check(ok(clip + "/voice", JsonValue.obj()).get("voice").dbl("duration") > 0.5);
            eq(FakeOnline.seen("/v1/audio/speech"), before + 1);
            JsonValue b = FakeOnline.last().get("body");
            check(b.is("input", "First line") && b.is("instructions", "whispering") && b.is("voice", "verse"), b);
        } finally { Steps.drop(r, p); }
    }

    /** A new address needs the key again; the card's Test uses the saved key only at the saved address. */
    private static void changing(TestContext ctx, String id) {
        String one = ALL + "/" + id;
        check(ok(TRY, JsonValue.obj("own", voice(), "id", id)).str("audio").startsWith("data:audio/wav"));
        check(error(TRY, JsonValue.obj("own", voice().with("address", AT + "/v2"), "id", id)).contains("paste the key again"));
        check(error(one, JsonValue.obj("address", AT + "/v2")).contains("paste the key again"));
        check(ok(one, JsonValue.obj("name", "TEST own voice renamed", "model", "other-model")).is("model", "other-model"));
        JsonValue m = ok(one, JsonValue.obj("address", "https://models.example.com/v1", "key", FakeOnline.OTHER_KEY));
        check(m.is("address", "https://models.example.com/v1") && m.is("company", "models.example.com"), m);
        check(Text.read(keys(ctx)).contains(FakeOnline.OTHER_KEY) && !Text.read(keys(ctx)).contains(FakeOnline.KEY));
        ok(one, JsonValue.obj("usage_notes", "Mine"));
        check(state().get("local_models").byId(id).is("usage_notes", "Mine"));
    }
}
