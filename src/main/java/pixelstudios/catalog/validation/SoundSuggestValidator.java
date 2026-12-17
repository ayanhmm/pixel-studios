package pixelstudios.catalog.validation;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.Map;

/** (2026-12-11) Whether a scene's spoken words can be looked through for sound effects (POST /api/audio/suggest). */
public final class SoundSuggestValidator {
    private SoundSuggestValidator() {}

    /** At most this many words, each at most MAX_WORD characters, and at most MAX_PINNED sounds pinned now. */
    static final int MAX_WORDS = 400, MAX_WORD = 60, MAX_PINNED = 48;

    /** body: {words: [word or {word, start?}], sfx?: [{audio, when}]}; the problem, or null. */
    public static String error(Map<String, Object> body) {
        if (!(body.get(Keys.WORDS) instanceof java.util.List<?> words) || words.size() > MAX_WORDS)
            return "words is a list of at most " + MAX_WORDS + " spoken words";
        for (Object o : words) {
            Object w = o instanceof Map ? Util.map(o).get(Keys.WORD) : o;
            if (!(w instanceof String s) || s.length() > MAX_WORD) return "each word is text of at most " + MAX_WORD + " characters, or {word, start}";
            Object st = o instanceof Map ? Util.map(o).get(Keys.START) : null;
            if (st != null && !(st instanceof Number n && n.doubleValue() >= 0 && n.doubleValue() <= 3600)) return "a word's start is seconds into the scene";
        }
        Object sfx = body.get(Keys.SFX);
        if (sfx != null && (!(sfx instanceof java.util.List<?> l) || l.size() > MAX_PINNED)) return "sfx is the scene's sounds now: a list of at most " + MAX_PINNED;
        return null;
    }
}
