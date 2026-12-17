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
import java.util.List;

import static testsupport.helpers.Api.ok;
import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;

/** Test group: sfxr_text. */
final class SfxrTextTests {
    private SfxrTextTests() {}

    private record Made(JsonValue d, byte[] raw) {}

    private static Made made(JsonValue params) {
        JsonValue d = ok("/api/voice-studio/sfxr/render", JsonValue.obj("params", params));
        return new Made(d, AudioChecks.served(d.str("url")));
    }

    /**
     * 2026-12-09 (owner: a code-based generator in a strict, existing format): sounds written as sfxr / jsfxr text, a fixed
     * list of named numbers the studio checks and renders itself (nothing pasted runs); random ones drawn by kind on a
     * seed; saved as an effect with its text kept; the page and the docs say so.
     */
    static void sfxrText(TestContext ctx) {
        JsonValue cat = Api.get("/api/voice-studio/sfxr/presets");
        eq(cat.get("presets").strs("id"), List.of("coin", "laser", "explosion", "powerup", "hit", "jump", "blip"), cat.get("presets"));
        check(cat.get("parameters").size() == 24 && cat.get("parameters").get(0).str("name").equals("wave_type"), cat.get("parameters").size());
        for (JsonValue x : cat.get("presets")) {
            String id = x.str("id");
            JsonValue a = ok("/api/voice-studio/sfxr/make", JsonValue.obj("preset", id, "seed", 3));
            eq(a, ok("/api/voice-studio/sfxr/make", JsonValue.obj("preset", id, "seed", 3)), "the same seed draws the same sound");
            check(!a.get("params").is(ok("/api/voice-studio/sfxr/make", JsonValue.obj("preset", id, "seed", 4)).get("params")), id);
            Made m = made(a.get("params"));
            AudioChecks.Wav w = AudioChecks.wav(m.raw());
            double duration = m.d().dbl("duration");
            check(w.rate() == 48000 && w.channels() == 1 && w.width() == 2 && 0.02 < duration && duration < 8, id, m.d());
            boolean inRange = true;
            for (short v : w.samples()) inRange &= Math.abs((int) v) < 32768;
            check(w.peak() > 0.3 && inRange, id);
        }
        JsonValue square = JsonValue.obj("wave_type", 2, "p_base_freq", 0.5, "p_env_decay", 0.3);
        byte[] one = made(square).raw();
        byte[] two = made(square).raw();
        check(Arrays.equals(one, two), "the same text, the same sound");
        check(ok("/api/voice-studio/sfxr/render", JsonValue.obj("params", JsonValue.obj())).get("params").get("p_env_sustain").is(0.3), "anything left out is neutral");
        ok("/api/voice-studio/sfxr/render", JsonValue.obj("params", JsonValue.obj("oldParams", true, "sample_rate", 44100, "sample_size", 8, "wave_type", 3)));   // as jsfxr writes it
        Object[][] wrong = {{JsonValue.obj("os", 1), "isn't a sfxr parameter"}, {JsonValue.obj("p_base_freq", 2), "p_base_freq is 0 to 1"}, {JsonValue.obj("p_freq_ramp", -2), "p_freq_ramp is -1 to 1"}, {JsonValue.obj("wave_type", 4), "wave_type is"},
                {JsonValue.obj("wave_type", 1.5), "wave_type is"}, {JsonValue.obj("p_env_decay", "x"), "p_env_decay is"}, {JsonValue.obj("sample_rate", 1234), "sample_rate is"}, {JsonValue.obj("sample_size", 12), "sample_size is"},
                {JsonValue.obj("oldParams", "yes"), "oldParams is"}};
        for (Object[] bad : wrong) {
            Http.Res e = Support.post("/api/voice-studio/sfxr/render", JsonValue.obj("params", bad[0]));
            check(e.status() == 400 && e.error().contains((String) bad[1]), bad[0], e);
        }
        check(Support.status("POST", "/api/voice-studio/sfxr/make", JsonValue.obj("preset", "kazoo")) == 400
                && Support.status("POST", "/api/voice-studio/sfxr/make", JsonValue.obj("preset", "coin", "seed", -1)) == 400);
        JsonValue saved = ok("/api/voice-studio/sfxr/save", JsonValue.obj("params", JsonValue.obj("wave_type", 0, "p_base_freq", 0.6, "p_env_decay", 0.25), "name", "TEST coin", "tags", JsonValue.arr("game"))).get("audio");
        try {
            JsonValue tags = saved.get("tags");
            check(saved.str("kind").equals("effect") && saved.get("sfxr").get("p_base_freq").is(0.6) && tags.get(0).str().equals("sound effect") && tags.get(1).str().equals("sfxr") && tags.contains("game"), saved);
            for (JsonValue body : List.of(JsonValue.obj("params", JsonValue.obj(), "name", ""), JsonValue.obj("params", JsonValue.obj("bad", 1), "name", "TEST bad"), JsonValue.obj("params", JsonValue.obj(), "name", "x".repeat(81))))
                check(Support.status("POST", "/api/voice-studio/sfxr/save", body) == 400, body);
        } finally {
            Api.delete("/api/audio/" + saved.str("id"));
        }
        String vs = Api.addonSource("voice studio");
        for (String part : List.of("async function sfxrMaker(", "voice-studio/sfxr/render", "voice-studio/sfxr/save", "sf-hear", "vsp-sfxr", "sfxr: sfxrMaker"))
            check(vs.contains(part), part);
        check(Api.pageSource().contains("au-sfxr"));
        check(Text.read(TestEnvironment.ROOT.resolve("user-additional-features/voice studio/server/web/VoiceStudioRoutes.java")).contains("SfxrRoutes"));
    }
}
