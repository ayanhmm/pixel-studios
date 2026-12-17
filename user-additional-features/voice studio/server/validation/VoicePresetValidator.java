package pixelstudios.addons.voicestudio.validation;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.voices.VoiceEffects;
import java.util.List;
import java.util.Map;

/** Whether a voice of the owner's can be kept. Each check says why not, or null. */
public final class VoicePresetValidator {
    private VoicePresetValidator() {}

    private static final int MAX_VOICES = 60, MAX_NAME = 40;

    public static String fieldsError(Map<String, Object> b) {
        for (String k : b.keySet()) if (!List.of("id", "name", "clean", "voice").contains(k)) return "A voice has id, name, clean and voice, not " + k;
        return null;
    }

    public static String nameError(String name) {
        return name.isEmpty() || name.length() > MAX_NAME ? "Give the voice a name of 1 to " + MAX_NAME + " characters." : null;
    }

    public static String settingsError(Map<String, Object> clean, Map<String, Object> voice) {
        String bad = VoiceEffects.error(Util.obj(Keys.CLEAN, clean, Keys.VOICE, voice));
        return bad == null ? null : bad.replace("effects", "the voice's settings");
    }

    /** Why one more can't be added to the voices kept. */
    public static String roomError(int kept) {
        return kept >= MAX_VOICES ? "You can keep at most " + MAX_VOICES + " voices: delete one first." : null;
    }
}
