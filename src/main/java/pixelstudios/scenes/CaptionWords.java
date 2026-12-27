package pixelstudios.scenes;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * A scene's captions: its narration, or words of its own ({@code caption_text}; 2026-12-27, the owner).
 *
 * <p>Picking words of its own empties the narration. What the scene said (its narration, its lines and its voice) is then set aside in
 * {@code narration_kept}, so nothing is spoken from it, and it all comes back when the captions follow the narration again, or on Undo.
 */
public final class CaptionWords {
    private CaptionWords() {}

    private static final List<String> SAID = List.of(Keys.NARRATION, Keys.LINES, Keys.VOICE, Keys.VOICE_REMAKE);

    public static boolean own(Map<String, Object> clip) { return !Util.str(clip, Keys.CAPTION_TEXT).isBlank(); }

    /** What the scene says now, taken before a change. */
    public static Map<String, Object> said(Map<String, Object> clip) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : SAID) if (clip.get(k) != null) out.put(k, clip.get(k));
        return out;
    }

    /** After a change that gave the scene captions of its own and emptied its narration: what it said is set aside. */
    public static void setAside(Map<String, Object> clip, Map<String, Object> body, boolean ownBefore, Map<String, Object> saidBefore) {
        if (ownBefore || !own(clip) || !body.containsKey(Keys.NARRATION) || clip.containsKey(Keys.NARRATION) || saidBefore.isEmpty()) return;
        for (String k : SAID) clip.remove(k);
        clip.put(Keys.NARRATION_KEPT, saidBefore);
    }

    /** After a change that made the captions follow the narration again: what was set aside comes back, unless new words were written since. */
    public static void bringBack(Map<String, Object> clip) {
        if (own(clip) || !clip.containsKey(Keys.NARRATION_KEPT)) return;
        Map<String, Object> kept = Util.map(clip.remove(Keys.NARRATION_KEPT));
        String now = Util.str(clip, Keys.NARRATION).strip();
        if (!now.isEmpty() && !now.equals(Util.str(kept, Keys.NARRATION).strip())) return;
        clip.remove(Keys.VOICE_REMAKE);
        for (String k : SAID) if (kept.get(k) != null) clip.put(k, kept.get(k));
    }
}
