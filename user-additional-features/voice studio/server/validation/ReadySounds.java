package pixelstudios.addons.voicestudio.validation;

import pixelstudios.addons.voicestudio.api.VoiceStudioKeys;
import pixelstudios.config.Config;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.Util;

import java.util.Collections;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;

/**
 * (2027-01-02, the owner: "SoundStarters.java… names and plain values") The ready recipes a sound effect starts from: the
 * cards in this add-on's resources/configs/catalog/sound-starters/, read by the studio at start ({@code Config.builtinCards}).
 * Each one's recipe is checked as a person's own is ({@link RecipeValidator#recipe}); a wrong one is left out and named in
 * the log. Each keeps its seed, so a starter sounds the same every time.
 */
public final class ReadySounds {
    private ReadySounds() {}

    /** The cards' kind: {@code resources/configs/catalog/sound-starters/<id>.json}. */
    public static final String KIND = "sound-starters";

    private static volatile List<Map<String, Object>> readFrom;
    private static volatile List<Map<String, Object>> ready = List.of();

    /** The starters, in order: {id, name, about, recipe}, the recipe checked and filled in. */
    public static List<Map<String, Object>> all() {
        List<Map<String, Object>> cards = Config.builtinCards(KIND);
        if (cards != readFrom) {
            List<Map<String, Object>> out = new ArrayList<>();
            for (Map<String, Object> c : cards) {
                try {
                    if (Util.str(c, Keys.NAME).isBlank() || Util.str(c, VoiceStudioKeys.ABOUT).isBlank()) throw new IllegalArgumentException("it needs a name and an about");
                    if (!(c.get(Keys.RECIPE) instanceof Map<?, ?> r) || !(r.get(VoiceStudioKeys.SEED) instanceof Number)) throw new IllegalArgumentException("its recipe needs a seed, so it sounds the same every time");
                    out.add(Collections.unmodifiableMap(Util.obj(Keys.ID, c.get(Keys.ID), Keys.NAME, c.get(Keys.NAME), VoiceStudioKeys.ABOUT, c.get(VoiceStudioKeys.ABOUT),
                            Keys.RECIPE, RecipeValidator.recipe(Util.map(c.get(Keys.RECIPE))))));
                } catch (IllegalArgumentException x) {
                    Log.warn("Built-in cards: configs/catalog/" + KIND + "/" + Util.str(c, Keys.ID) + ".json (voice studio): " + x.getMessage() + "; left out");
                }
            }
            ready = Collections.unmodifiableList(out);
            readFrom = cards;
        }
        return ready;
    }
}
