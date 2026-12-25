package addontests.voicestudio;

import pixelstudios.web.addons.AudioChecks;
import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.TestContext;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Http;
import testsupport.helpers.JsonValue;
import testsupport.helpers.Text;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Api.state;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: sound_recipes. */
final class SoundRecipesTests {
    private SoundRecipesTests() {}

    private record Made(JsonValue d, byte[] raw) {}

    private static Made made(JsonValue recipe) {
        JsonValue d = ok("/api/voice-studio/sfx/render", JsonValue.obj("recipe", recipe));
        return new Made(d, AudioChecks.served(d.str("url")));
    }

    /** A one-second recipe of one sine layer with these settings too. */
    private static JsonValue two(Object... settings) {
        JsonValue layer = JsonValue.obj("source", "sine");
        for (int i = 0; i < settings.length; i += 2) layer.put((String) settings[i], settings[i + 1]);
        return JsonValue.obj("length", 1, "layers", JsonValue.arr(layer));
    }

    private static JsonValue layers(Object... l) { return JsonValue.obj("layers", JsonValue.arr(l)); }

    /**
     * 2026-12-09 (owner: "an option to add code pieces ... to create sound effects", he chose recipes): a sound effect is a
     * list of layers of plain settings, checked and rendered by the studio (nothing pasted ever runs); the same recipe
     * gives the same sound; saved as an effect with its recipe kept; the page and the docs say so.
     */
    static void soundRecipes(TestContext ctx) {
        JsonValue cat = Api.get("/api/voice-studio/sfx/starters");
        eq(cat.get("starters").strs("id"), List.of("bell", "whoosh", "drum", "impact", "zap", "ding", "wind", "heartbeat"), cat.get("starters"));
        check(cat.get("sources").get(0).str().equals("sine") && cat.get("filters").is(List.of("low", "high", "band")) && cat.get("limits").num("layers") == 8, cat);
        for (JsonValue x : cat.get("starters")) {
            Made m = made(x.get("recipe"));
            AudioChecks.Wav w = AudioChecks.wav(m.raw());
            check(w.rate() == 48000 && w.channels() == 1 && w.width() == 2 && Math.abs(m.d().dbl("duration") - x.get("recipe").dbl("length")) < 0.01, x.str("id"));
            check(0.6 < w.peak() && w.peak() < 0.72, x.str("id"), "its peak is about -3 dB");
        }
        JsonValue rec = JsonValue.obj("length", 1, "seed", 4, "layers", JsonValue.arr(JsonValue.obj("source", "noise-white", "decay", 0.2)));
        byte[] a = made(rec).raw();
        byte[] b = made(rec).raw();
        byte[] c = made(rec.with("seed", 5)).raw();
        check(Arrays.equals(a, b) && !Arrays.equals(a, c), "same recipe, same sound; another seed, other noise");
        JsonValue full = ok("/api/voice-studio/sfx/render", JsonValue.obj("recipe", JsonValue.obj("length", 1, "layers", JsonValue.arr(JsonValue.obj("source", "sine", "freq", 300, "freq_end", 100))))).get("recipe").get("layers").get(0);
        check(full.str("source").equals("sine") && full.get("freq").is(300) && full.get("freq_end").is(100) && full.get("attack").is(0.005) && full.get("gain").is(80), full);
        JsonValue none = JsonValue.obj();
        Object[][] wrong = {{layers(), "1 to 8 layers"}, {JsonValue.obj("layers", Collections.nCopies(9, none)), "1 to 8 layers"}, {JsonValue.obj("length", 20, "layers", JsonValue.arr(none)), "length is"},
                {layers(JsonValue.obj("source", "violin")), "layer 1: source is"}, {layers(JsonValue.obj("freq", 5)), "layer 1: freq is"},
                {two("filter", JsonValue.obj("type", "wobble", "freq", 100)), "filter type is"}, {two("filter", JsonValue.obj("type", "low", "freq", 100, "cutoff", 3)), "A filter has"},
                {two("echo", JsonValue.obj("delay", 5)), "delay is"}, {two("repeat", JsonValue.obj("count", 99)), "count is"}, {two("colour", 1), "A layer has"}, {layers(none, JsonValue.obj("gain", 500)), "layer 2: gain is"},
                {JsonValue.obj("layers", JsonValue.arr(none), "code", "x"), "A recipe has"}, {layers("os.system('x')"), "layer 1 is a group"}, {JsonValue.obj("seed", -1, "layers", JsonValue.arr(none)), "seed is"}};
        for (Object[] bad : wrong) {
            Http.Res e = Support.post("/api/voice-studio/sfx/render", JsonValue.obj("recipe", bad[0]));
            check(e.status() == 400 && e.error().contains((String) bad[1]), bad[0], e);
        }
        // saved as an effect, its recipe kept
        JsonValue bell = cat.get("starters").get(0).get("recipe");
        JsonValue saved = ok("/api/voice-studio/sfx/save", JsonValue.obj("recipe", bell, "name", "TEST bell", "tags", JsonValue.arr("magic"))).get("audio");
        try {
            check(saved.str("kind").equals("effect") && saved.get("recipe").get("length").is(3.5) && saved.get("recipe").get("layers").size() == 4 && Math.abs(saved.dbl("duration") - 3.5) < 0.1, saved);
            JsonValue tags = saved.get("tags");
            check(tags.get(0).str().equals("sound effect") && tags.get(1).str().equals("made from a recipe") && tags.contains("magic"), tags);
            check(state().get("audio").byId(saved.str("id")).get("recipe").num("seed") == 1);
            for (JsonValue body : List.of(JsonValue.obj("recipe", bell, "name", ""), JsonValue.obj("recipe", JsonValue.obj("layers", JsonValue.arr()), "name", "TEST bad"), JsonValue.obj("recipe", bell, "name", "x".repeat(81))))
                check(Support.status("POST", "/api/voice-studio/sfx/save", body) == 400, body);
        } finally {
            Api.delete("/api/audio/" + saved.str("id"));
        }
        String vs = Api.addonSource("voice studio");
        for (String part : List.of("async function soundMaker(", "voice-studio/sfx/render", "voice-studio/sfx/save", "sx-hear", "vsp-sfx", "sfx: soundMaker"))
            check(vs.contains(part), part);
        String app = Api.pageSource();
        check(app.contains("[\"go-sound\", \"Workshop ↗\"]") && app.contains("au-recipe"));
        check(Text.read(TestEnvironment.ROOT.resolve("user-additional-features/voice studio/server/web/VoiceStudioRoutes.java")).contains("SoundRecipeRoutes"));
    }
}
