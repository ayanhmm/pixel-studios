package addontests.voicestudio.unit;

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

/** Unit tests: what the voice studio accepts (plan values, music beds, recipes, sfxr text, voices). */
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
        eq(refused(() -> MusicSettingsValidator.settings(Util.obj("mood", "sad"))), "mood is calm, tense, epic, playful, devotional");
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
        eq(VoicePresetValidator.fieldsError(Util.obj("pitch", 1L)), "A voice has id, name, clean and voice, not pitch");
        eq(VoicePresetValidator.nameError("x".repeat(41)), "Give the voice a name of 1 to 40 characters.");
        eq(VoicePresetValidator.settingsError(Util.obj(), Util.obj("pitch", 2L)), null);
        check(VoicePresetValidator.settingsError(Util.obj(), Util.obj("pitch", 99L)).startsWith("the voice's settings"));
        eq(VoicePresetValidator.roomError(59), null);
        eq(VoicePresetValidator.roomError(60), "You can keep at most 60 voices: delete one first.");
    }
}
