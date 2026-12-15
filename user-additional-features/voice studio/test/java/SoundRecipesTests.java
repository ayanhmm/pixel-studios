package addontests.voicestudio;

import pixelstudios.web.addons.AudioChecks;
import pixelstudios.web.addons.Support;
import testsupport.helpers.Api;
import testsupport.helpers.Ctx;
import testsupport.helpers.Env;
import testsupport.helpers.Http;
import testsupport.helpers.J;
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

    private record Made(J d, byte[] raw) {}

    private static Made made(J recipe) {
        J d = ok("/api/voice-studio/sfx/render", J.obj("recipe", recipe));
        return new Made(d, AudioChecks.served(d.str("url")));
    }

    /** A one-second recipe of one sine layer with these settings too. */
    private static J two(Object... settings) {
        J layer = J.obj("source", "sine");
        for (int i = 0; i < settings.length; i += 2) layer.put((String) settings[i], settings[i + 1]);
        return J.obj("length", 1, "layers", J.arr(layer));
    }

    private static J layers(Object... l) { return J.obj("layers", J.arr(l)); }

    /**
     * 2026-12-09 (owner: "an option to add code pieces ... to create sound effects", he chose recipes): a sound effect is a
     * list of layers of plain settings, checked and rendered by the studio (nothing pasted ever runs); the same recipe
     * gives the same sound; saved as an effect with its recipe kept; the page and the docs say so.
     */
    static void soundRecipes(Ctx ctx) {
        J cat = Api.get("/api/voice-studio/sfx/starters");
        eq(cat.get("starters").strs("id"), List.of("bell", "whoosh", "drum", "impact", "zap", "ding", "wind", "heartbeat"), cat.get("starters"));
        check(cat.get("sources").get(0).str().equals("sine") && cat.get("filters").is(List.of("low", "high", "band")) && cat.get("limits").num("layers") == 8, cat);
        for (J x : cat.get("starters")) {
            Made m = made(x.get("recipe"));
            AudioChecks.Wav w = AudioChecks.wav(m.raw());
            check(w.rate() == 48000 && w.channels() == 1 && w.width() == 2 && Math.abs(m.d().dbl("duration") - x.get("recipe").dbl("length")) < 0.01, x.str("id"));
            check(0.6 < w.peak() && w.peak() < 0.72, x.str("id"), "its peak is about -3 dB");
        }
        J rec = J.obj("length", 1, "seed", 4, "layers", J.arr(J.obj("source", "noise-white", "decay", 0.2)));
        byte[] a = made(rec).raw();
        byte[] b = made(rec).raw();
        byte[] c = made(rec.with("seed", 5)).raw();
        check(Arrays.equals(a, b) && !Arrays.equals(a, c), "same recipe, same sound; another seed, other noise");
        J full = ok("/api/voice-studio/sfx/render", J.obj("recipe", J.obj("length", 1, "layers", J.arr(J.obj("source", "sine", "freq", 300, "freq_end", 100))))).get("recipe").get("layers").get(0);
        check(full.str("source").equals("sine") && full.get("freq").is(300) && full.get("freq_end").is(100) && full.get("attack").is(0.005) && full.get("gain").is(80), full);
        J none = J.obj();
        Object[][] wrong = {{layers(), "1 to 8 layers"}, {J.obj("layers", Collections.nCopies(9, none)), "1 to 8 layers"}, {J.obj("length", 20, "layers", J.arr(none)), "length is"},
                {layers(J.obj("source", "violin")), "layer 1: source is"}, {layers(J.obj("freq", 5)), "layer 1: freq is"},
                {two("filter", J.obj("type", "wobble", "freq", 100)), "filter type is"}, {two("filter", J.obj("type", "low", "freq", 100, "cutoff", 3)), "A filter has"},
                {two("echo", J.obj("delay", 5)), "delay is"}, {two("repeat", J.obj("count", 99)), "count is"}, {two("colour", 1), "A layer has"}, {layers(none, J.obj("gain", 500)), "layer 2: gain is"},
                {J.obj("layers", J.arr(none), "code", "x"), "A recipe has"}, {layers("os.system('x')"), "layer 1 is a group"}, {J.obj("seed", -1, "layers", J.arr(none)), "seed is"}};
        for (Object[] bad : wrong) {
            Http.Res e = Support.post("/api/voice-studio/sfx/render", J.obj("recipe", bad[0]));
            check(e.status() == 400 && e.error().contains((String) bad[1]), bad[0], e);
        }
        // saved as an effect, its recipe kept
        J bell = cat.get("starters").get(0).get("recipe");
        J saved = ok("/api/voice-studio/sfx/save", J.obj("recipe", bell, "name", "TEST bell", "tags", J.arr("magic"))).get("audio");
        try {
            check(saved.str("kind").equals("effect") && saved.get("recipe").get("length").is(3.5) && saved.get("recipe").get("layers").size() == 4 && Math.abs(saved.dbl("duration") - 3.5) < 0.1, saved);
            J tags = saved.get("tags");
            check(tags.get(0).str().equals("sound effect") && tags.get(1).str().equals("made from a recipe") && tags.contains("magic"), tags);
            check(state().get("audio").byId(saved.str("id")).get("recipe").num("seed") == 1);
            for (J body : List.of(J.obj("recipe", bell, "name", ""), J.obj("recipe", J.obj("layers", J.arr()), "name", "TEST bad"), J.obj("recipe", bell, "name", "x".repeat(81))))
                check(Support.status("POST", "/api/voice-studio/sfx/save", body) == 400, body);
        } finally {
            Api.delete("/api/audio/" + saved.str("id"));
        }
        String vs = Api.addonSource("voice studio");
        for (String part : List.of("async function soundMaker(", "voice-studio/sfx/render", "voice-studio/sfx/save", "sx-hear", "vsp-sfx", "sfx: soundMaker"))
            check(vs.contains(part), part);
        String app = Api.pageSource();
        check(app.contains("[\"sfx\", \"🔊 Sound effect\"]") && app.contains("au-recipe"));
        check(Text.read(Env.ROOT.resolve("user-additional-features/voice studio/server/web/VoiceStudioRoutes.java")).contains("SoundRecipeRoutes"));
    }
}
