package pixelstudios.addons.voicestudio.validation;

import pixelstudios.config.Config;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.Util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * (2027-01-02, the owner: "voice tuning (VS_PRESETS in page/studio/open.js)" as cards) The ready-made voice tunings: the cards in
 * this add-on's resources/configs/catalog/voice-tuning/, {id, name, picture, voice, description, tags}, read by the studio at start
 * ({@code Config.builtinCards}) and sent to the page with the person's own (GET voice-studio/voices, "ready"). Each is checked as
 * a person's own is ({@link VoicePresetValidator}); a wrong one is left out and named in the log.
 */
public final class ReadyTunings {
    private ReadyTunings() {}

    private static volatile List<Map<String, Object>> readFrom, ready = List.of();

    public static List<Map<String, Object>> all() {
        List<Map<String, Object>> cards = Config.builtinCards("voice-tuning");
        if (cards != readFrom) {
            List<Map<String, Object>> out = new ArrayList<>();
            for (Map<String, Object> c : cards) {
                Map<String, Object> plain = new LinkedHashMap<>(c);
                plain.remove(Keys.BUILTIN);
                Object picture = plain.remove("picture");
                String bad = VoicePresetValidator.fieldsError(plain);
                if (bad == null) bad = VoicePresetValidator.nameError(Util.str(plain, Keys.NAME));
                if (bad == null && !(picture == null || picture instanceof String p && p.length() <= 8)) bad = "the picture is one emoji";
                if (bad == null) bad = VoicePresetValidator.settingsError(Util.map(plain.get(Keys.CLEAN)), Util.map(plain.get(Keys.VOICE)));
                if (bad != null) Log.warn("Built-in cards: configs/catalog/voice-tuning/" + Util.str(c, Keys.ID) + ".json (voice studio): " + bad + "; left out");
                else out.add(c);
            }
            ready = List.copyOf(out);
            readFrom = cards;
        }
        return ready;
    }
}
