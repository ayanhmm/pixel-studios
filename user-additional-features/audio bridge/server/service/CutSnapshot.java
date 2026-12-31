package pixelstudios.addons.audiobridge.service;

import pixelstudios.addons.audiobridge.api.AudioBridgeKeys;
import pixelstudios.scenes.TimeMarks;
import pixelstudios.store.StoreSaves;
import pixelstudios.util.Json;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.videos.AudioMix;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What cutting a video to a song changes, kept before it changes, and put back exactly (Undo): each scene's Length (and
 * whether it was the voice's own), its named marks, the video's music and background music, and the add-on's setting.
 */
public final class CutSnapshot {
    private CutSnapshot() {}

    static final String SCENES = "scenes", AUTO = "length_auto";

    /** The video as it is now, for Undo. Under the lock. */
    public static Map<String, Object> take(Map<String, Object> reel) {
        Map<String, Object> scenes = new LinkedHashMap<>();
        for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS)))
            scenes.put(Util.str(c, Keys.ID), Util.obj(Keys.LENGTH, c.get(Keys.LENGTH), AUTO, Util.truthy(c, Keys.LENGTH_AUTO), Keys.TIME_MARKS, copy(c.get(Keys.TIME_MARKS))));
        return Util.obj(AudioBridgeKeys.VIDEO_FIELD, copy(reel.get(AudioBridgeKeys.VIDEO_FIELD)), Keys.AUDIO, copy(reel.get(Keys.AUDIO)),
                Keys.BACKGROUND_MUSIC, copy(reel.get(Keys.BACKGROUND_MUSIC)), SCENES, scenes);
    }

    /** Why a snapshot can't be put back on this video, or null. Scenes added since are left as they are. */
    public static String error(Map<String, Object> reel, Object o) {
        if (!(o instanceof Map<?, ?>)) return "before must be what the change answered";
        Map<String, Object> b = Util.map(o);
        String bad = AudioMix.audioError(b.get(Keys.AUDIO));
        if (bad == null) bad = AudioMix.backgroundError(b.get(Keys.BACKGROUND_MUSIC));
        if (bad != null) return bad;
        if (b.get(AudioBridgeKeys.VIDEO_FIELD) != null && Setting.error(b.get(AudioBridgeKeys.VIDEO_FIELD)) != null) return Setting.error(b.get(AudioBridgeKeys.VIDEO_FIELD));
        for (Map.Entry<String, Object> e : Util.map(b.get(SCENES)).entrySet()) {
            Map<String, Object> s = Util.map(e.getValue());
            if (s.get(Keys.LENGTH) != null && !(s.get(Keys.LENGTH) instanceof Number n && n.doubleValue() >= 0.5 && n.doubleValue() <= 600)) return "a scene's length is 0.5 to 600 seconds";
            if (s.get(Keys.TIME_MARKS) != null && TimeMarks.error(s.get(Keys.TIME_MARKS)) != null) return TimeMarks.error(s.get(Keys.TIME_MARKS));
        }
        return null;
    }

    /** Puts it back (checked first with {@link #error}). Under the lock. */
    public static void restore(Map<String, Object> reel, Map<String, Object> b) {
        Map<String, Object> scenes = Util.map(b.get(SCENES));
        for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS))) {
            if (!(scenes.get(Util.str(c, Keys.ID)) instanceof Map<?, ?> m)) continue;
            Map<String, Object> s = Util.map(m);
            boolean changed = false;
            if (!String.valueOf(c.get(Keys.LENGTH)).equals(String.valueOf(s.get(Keys.LENGTH))) || Util.truthy(c, Keys.LENGTH_AUTO) != Util.truthy(s, AUTO)) {
                put(c, Keys.LENGTH, s.get(Keys.LENGTH));
                if (Util.truthy(s, AUTO)) c.put(Keys.LENGTH_AUTO, true); else c.remove(Keys.LENGTH_AUTO);
                changed = true;
            }
            Map<String, Object> marks = s.get(Keys.TIME_MARKS) == null ? null : TimeMarks.clean(s.get(Keys.TIME_MARKS));
            if (!String.valueOf(c.get(Keys.TIME_MARKS)).equals(String.valueOf(marks))) { put(c, Keys.TIME_MARKS, marks); changed = true; }
            if (changed) StoreSaves.saveClip(reel, c);
        }
        boolean sound = !String.valueOf(reel.get(Keys.AUDIO)).equals(String.valueOf(b.get(Keys.AUDIO))) || !String.valueOf(reel.get(Keys.BACKGROUND_MUSIC)).equals(String.valueOf(b.get(Keys.BACKGROUND_MUSIC)));
        put(reel, Keys.AUDIO, b.get(Keys.AUDIO));
        put(reel, Keys.BACKGROUND_MUSIC, b.get(Keys.BACKGROUND_MUSIC));
        put(reel, AudioBridgeKeys.VIDEO_FIELD, b.get(AudioBridgeKeys.VIDEO_FIELD));
        if (sound && Util.truthy(reel, Keys.FINAL)) reel.put(Keys.FINAL_STALE, true);
        StoreSaves.saveReel(reel);
    }

    static void put(Map<String, Object> m, String k, Object v) { if (v == null) m.remove(k); else m.put(k, copy(v)); }
    /** A deep copy of plain JSON values (null stays null). */
    static Object copy(Object v) { return v == null ? null : Json.parse(Json.write(v)); }
}
