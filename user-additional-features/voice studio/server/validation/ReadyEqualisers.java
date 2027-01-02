package pixelstudios.addons.voicestudio.validation;

import pixelstudios.config.Config;
import pixelstudios.util.Keys;
import pixelstudios.util.Log;
import pixelstudios.util.Util;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * (2027-01-02, the owner: "One file per card") The ready-made equalisers, by id (their ids never change: videos and voice cards
 * keep them): the cards in this add-on's resources/configs/catalog/equalisers/, read by the studio at start
 * ({@code Config.builtinCards}). Each is checked as a person's own is ({@link EqualiserValidator#eq}); a wrong one is left out and
 * named in the log. They are given as they are in the file, without the studio's {@code builtin} mark (this add-on marks them
 * {@code built_in} where it lists them, as before).
 */
public final class ReadyEqualisers {
    private ReadyEqualisers() {}

    private static volatile List<Map<String, Object>> readFrom;
    private static volatile Map<String, Map<String, Object>> ready = Map.of();

    /** The ready-made ones by id, in the Catalog's order. */
    public static Map<String, Map<String, Object>> all() {
        List<Map<String, Object>> cards = Config.builtinCards("equalisers");
        if (cards != readFrom) {
            Map<String, Map<String, Object>> out = new LinkedHashMap<>();
            for (Map<String, Object> c : cards) {
                Map<String, Object> e = new LinkedHashMap<>(c);
                e.remove(Keys.BUILTIN);
                try {
                    EqualiserValidator.eq(e);
                    String name = Util.str(e, Keys.NAME);
                    if (name.isBlank()) throw new IllegalArgumentException("it has no name");
                    out.putIfAbsent(Util.str(e, Keys.ID), Collections.unmodifiableMap(e));
                } catch (IllegalArgumentException x) {
                    Log.warn("Built-in cards: configs/catalog/equalisers/" + Util.str(c, Keys.ID) + ".json (voice studio): " + x.getMessage() + "; left out");
                }
            }
            ready = Collections.unmodifiableMap(out);
            readFrom = cards;
        }
        return ready;
    }
}
