package addontests.voicestudio.unit;

import pixelstudios.addons.voicestudio.api.Equalisers;
import pixelstudios.addons.voicestudio.render.EqualiserFilters;
import pixelstudios.addons.voicestudio.validation.EqualiserValidator;
import pixelstudios.addons.voicestudio.validation.ReadyEqualisers;
import pixelstudios.addons.voicestudio.validation.MusicSettingsValidator;
import pixelstudios.addons.voicestudio.validation.RecipeValidator;
import pixelstudios.addons.voicestudio.validation.SfxrValidator;
import pixelstudios.addons.voicestudio.validation.SoundNameValidator;
import pixelstudios.addons.voicestudio.validation.Values;
import pixelstudios.addons.voicestudio.validation.VoicePresetValidator;
import pixelstudios.util.Util;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import static testsupport.helpers.Check.check;
import static testsupport.helpers.Check.eq;
import static testsupport.helpers.Check.fail;

/** Unit tests: what the voice studio accepts (plan values, music beds, recipes, sfxr text, voices, equalisers). */
public final class VoiceStudioValidatorsTest {
    private VoiceStudioValidatorsTest() {}

    private static String refused(Supplier<Object> call) {
        try { call.get(); } catch (IllegalArgumentException e) { return e.getMessage(); }
        throw fail("accepted");
    }

    public static void run() {
        eq(Values.num(Util.obj(), "gap", 0, 10, 3), 3.0);
        eq(refused(() -> Values.num(Util.obj("gap", 11L), "gap", 0, 10, 0)), "gap is 0 to 10");
        eq(Values.pick(Util.obj(), "look", List.of("none", "radio")), "none");
        eq(refused(() -> Values.pick(Util.obj("look", "x"), "look", List.of("none", "radio"))), "look is none, radio");

        Map<String, Object> bed = MusicSettingsValidator.settings(Util.obj("seed", 7L));
        eq(bed.get("mood"), "calm");
        eq(bed.get("key"), "C");
        eq(bed.get("tempo"), 60L);
        eq(refused(() -> MusicSettingsValidator.settings(Util.obj("mood", "sad"))), "mood is calm, tense, epic, playful, devotional, hip-hop, dark-trap");
        eq(refused(() -> MusicSettingsValidator.settings(Util.obj("melody", "flute"))), "melody goes with an abc tune");

        eq(RecipeValidator.recipe(Util.obj("seed", 1L, "layers", List.of(Util.obj()))).get("length"), 2.0);
        eq(refused(() -> RecipeValidator.recipe(Util.obj())), "A recipe has 1 to 8 layers.");
        eq(refused(() -> RecipeValidator.recipe(Util.obj("layers", List.of(Util.obj("source", "x"))))),
                "layer 1: source is sine, triangle, square, saw, noise-white, noise-pink, noise-brown");

        eq(SfxrValidator.params(Util.obj()).get("p_lpf_freq"), 1.0);
        eq(refused(() -> SfxrValidator.params(Util.obj("p_duty", 2L))), "p_duty is 0 to 1");
        eq(refused(() -> SfxrValidator.preset("boing")), "preset is coin, laser, explosion, powerup, hit, jump, blip");
        eq(SfxrValidator.seed(null), null);
        eq(refused(() -> SfxrValidator.seed(1.5)), "seed is a whole number, 0 to 2147483647");

        eq(SoundNameValidator.error("A bell"), null);
        eq(SoundNameValidator.error(""), "Give it a name of at most 80 characters.");
        eq(VoicePresetValidator.fieldsError(Util.obj("pitch", 1L)), "A voice tuning has id, name, description, tags, clean and voice, not pitch");
        eq(VoicePresetValidator.fieldsError(Util.obj("description", "Low.", "tags", List.of("soft"))), null);
        check(VoicePresetValidator.fieldsError(Util.obj("description", "x".repeat(301))).contains("300"));
        eq(VoicePresetValidator.nameError("x".repeat(41)), "Give the tuning a name of 1 to 40 characters.");
        eq(VoicePresetValidator.settingsError(Util.obj(), Util.obj("pitch", 2L)), null);
        check(VoicePresetValidator.settingsError(Util.obj(), Util.obj("pitch", 99L)).startsWith("the voice's settings"));
        eq(VoicePresetValidator.roomError(59), null);
        eq(VoicePresetValidator.roomError(60), "You can keep at most 60 voice tunings: delete one first.");

        // (2026-12-18) the equaliser: each band checked, filled in, and turned into ffmpeg's filters (lower-case text only)
        Map<String, Object> e = EqualiserValidator.eq(Util.obj("bands", List.of(Util.obj("type", "low_cut", "freq", 80L, "slope", 24L), Util.obj("type", "bell", "freq", 3000L, "gain", 2.5),
                Util.obj("type", "high_shelf", "freq", 9000L, "gain", -3L), Util.obj("type", "notch", "freq", 50L), Util.obj("type", "low_shelf", "freq", 120L, "gain", 4L, "on", false)), "gain", -6L));
        eq(EqualiserFilters.text(e), "highpass=f=80:poles=2,highpass=f=80:poles=2,equalizer=f=3000:t=q:w=1:g=2.5,treble=g=-3:f=9000:t=s:w=1,bandreject=f=50:t=q:w=10,volume=0.5012");
        eq(EqualiserFilters.text(EqualiserValidator.eq(Util.obj("bands", List.of(Util.obj("type", "bell", "freq", 500L))))), "");   // no gain: no change
        eq(refused(() -> EqualiserValidator.eq(Util.obj("bands", List.of(Util.obj("type", "bell", "freq", 5L))))), "freq is 20 to 20000");
        eq(refused(() -> EqualiserValidator.eq(Util.obj("bands", List.of(Util.obj("type", "bell", "freq", 500L, "gain", 30L))))), "gain is -18 to 18");
        eq(refused(() -> EqualiserValidator.eq(Util.obj("bands", List.of(Util.obj("type", "low_cut", "freq", 80L, "slope", 18L))))), "slope is 12 or 24 (dB an octave)");
        eq(refused(() -> EqualiserValidator.eq(Util.obj("bands", List.of(Util.obj("type", "wah", "freq", 80L))))), "type is " + String.join(", ", Equalisers.TYPES));
        eq(refused(() -> EqualiserValidator.eq(Util.obj("bands", List.of(Util.obj("freq", 80L))))), "A band needs its type: " + String.join(", ", Equalisers.TYPES));
        eq(refused(() -> EqualiserValidator.eq(Util.obj("bands", List.of(Util.obj("type", "bell", "freq", 80L, "colour", 1L))))), "A band has type, freq, gain, q, slope and on, not colour");
        eq(refused(() -> EqualiserValidator.eq(Util.obj("bands", java.util.Collections.nCopies(9, Util.obj("type", "bell", "freq", 80L))))), "An equaliser has at most 8 bands.");
        eq(refused(() -> EqualiserValidator.eq("bright")), "An equaliser is {bands, gain}.");
        eq(EqualiserValidator.nameError("x".repeat(41)), "Give the equaliser a name of 1 to 40 characters.");
        check(EqualiserValidator.isOwnId("eq-0a1b2c") && !EqualiserValidator.isOwnId("voice_clarity"));
        for (Map<String, Object> ready : ReadyEqualisers.all().values()) {
            String t = EqualiserFilters.text(EqualiserValidator.eq(ready));
            check(t.isEmpty() || t.matches("[a-z0-9=:.,_|-]{1,2000}"), ready.get("id"), t);
        }
        check(EqualiserFilters.text(EqualiserValidator.eq(ReadyEqualisers.all().get("voice_clarity"))).startsWith("highpass=f=80:poles=2,equalizer=f=250"));
        eq(EqualiserFilters.text(EqualiserValidator.eq(ReadyEqualisers.all().get("flat"))), "");
        eq(EqualiserFilters.forId("off"), null);
        eq(EqualiserFilters.forId("flat"), null);   // changes nothing: left out of a video's sound
        check(EqualiserFilters.forId("voice_clarity").startsWith("highpass"));
    }
}
