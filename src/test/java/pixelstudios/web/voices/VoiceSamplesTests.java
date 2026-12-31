package pixelstudios.web.voices;

import testsupport.helpers.Api;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Steps;
import testsupport.helpers.TestContext;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: voice_samples (2026-12-31, Catalog → Audio → Voice samples): the part kept, variants, what is refused, and where one is used. */
final class VoiceSamplesTests {
    private VoiceSamplesTests() {}

    private static final String PATH = "/api/voice-samples";

    private static Http.Res post(JsonValue body) { return Http.call("POST", PATH, body); }

    private static String sound(TestContext ctx, String name, double secs) {
        return Steps.upload("/api/audio/upload?kind=voice&name=TEST%20" + name, Steps.sine(ctx.tmp().resolve(name + ".mp3"), "sine=f=330:duration=" + secs), name + ".mp3").str("id");
    }

    static void voiceSamples(TestContext ctx) {
        String plain = sound(ctx, "vsplain", 5), hushed = sound(ctx, "vshushed", 3);
        JsonValue sent = JsonValue.obj("name", "TEST voice", "description", "An old man, low and slow.", "language", "en", "audio", plain, "from", 1, "to", 3, "sample_ok", true,
                "variants", JsonValue.arr(JsonValue.obj("delivery", "whisper", "audio", hushed)));
        eq(post(sent.without("sample_ok")).status(), 400);   // permission comes first
        eq(post(sent.with("to", 1.5)).status(), 400);   // half a second is too short to copy
        eq(post(sent.with("audio", "nope")).status(), 400);
        eq(post(sent.with("variants", JsonValue.arr(JsonValue.obj("delivery", "no such", "audio", hushed)))).status(), 400);
        eq(post(sent.with("wings", 1)).status(), 400);
        ok(PATH, sent);
        JsonValue x = mine();
        String id = x.str("id");
        check(id.startsWith("vs-") && Math.abs(x.dbl("duration") - 2) < 0.1, x);
        check(x.get("variants").get(0).is("delivery", "whisper") && x.get("variants").get(0).dbl("duration") > 2.8, x);
        Api.delete("/api/audio/" + plain);   // it has its own copy
        ok(PATH, JsonValue.obj("id", id, "description", "A young woman."));   // what isn't sent stays
        check(mine().is("description", "A young woman.") && mine().get("variants").list().size() == 1, mine());
        // a voice card uses it: it can't be deleted until the card lets it go
        String project = Steps.project("TEST vs").str("id");
        ok("/api/projects", JsonValue.obj("id", project, "voices", JsonValue.arr(JsonValue.obj("name", "A", "default", true, "sample", id))));
        eq(Http.call("DELETE", PATH + "/" + id, null).status(), 400);
        ok("/api/projects", JsonValue.obj("id", project, "voices", JsonValue.arr()));
        eq(Http.call("DELETE", PATH + "/" + id, null).status(), 200);
        check(state().get("voice_samples").list().stream().noneMatch(v -> v.is("id", id)));
        Api.delete("/api/audio/" + hushed);
        Api.delete("/api/projects/" + project);
    }

    private static JsonValue mine() { return state().get("voice_samples").list().stream().filter(v -> v.is("name", "TEST voice")).findFirst().orElseThrow(); }
}
