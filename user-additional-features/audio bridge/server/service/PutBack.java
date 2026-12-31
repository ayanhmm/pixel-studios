package pixelstudios.addons.audiobridge.service;

import pixelstudios.addons.audiobridge.api.AudioBridgeKeys;
import pixelstudios.addons.audiobridge.cuts.SceneTimes;
import pixelstudios.store.Records;
import pixelstudios.store.StoreSaves;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * The lengths a video's scenes had before it was first cut to a song (2026-12-31): remembered in its setting at the first
 * cut, and put back when the Audio bridge is turned off that way. A video cut before this was remembered gets each scene
 * as long as its voice instead. Under the store's lock.
 */
final class PutBack {
    private PutBack() {}

    /** Puts the lengths before the first cut on the setting about to be saved: the ones it had, or (first cut) as they are now. */
    static void remember(Map<String, Object> reel, Map<String, Object> s) {
        s.remove(AudioBridgeKeys.WAS);
        if (reel.get(AudioBridgeKeys.VIDEO_FIELD) instanceof Map<?, ?> m) {
            if (m.get(AudioBridgeKeys.WAS) instanceof Map<?, ?> was) s.put(AudioBridgeKeys.WAS, was);
            return;
        }
        Map<String, Object> was = new LinkedHashMap<>();
        for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS)))
            was.put(Util.str(c, Keys.ID), c.get(Keys.LENGTH) instanceof Number n && !Util.truthy(c, Keys.LENGTH_AUTO) ? n.doubleValue() : 0.0);
        s.put(AudioBridgeKeys.WAS, was);
    }

    /** Puts them back. A scene added since keeps its length, and so does one trimmed in its clip edit. */
    static void lengths(Map<String, Object> reel, Map<String, Object> s) {
        Map<String, Object> was = s.get(AudioBridgeKeys.WAS) instanceof Map<?, ?> w ? Util.map(w) : null;
        if (was != null && SceneTimes.of(reel).stream().noneMatch((x) -> s.get(AudioBridgeKeys.WAS) instanceof Map<?, ?> m && m.containsKey(x.id()))) was = null;   // a duplicate's scenes have new ids
        for (SceneTimes.Scene x : SceneTimes.of(reel)) {
            if (x.fixed() || was != null && !was.containsKey(x.id())) continue;
            Map<String, Object> c = Records.findClip(reel, x.id());
            double secs = was == null ? 0 : Util.num(was, x.id());
            String before = String.valueOf(c.get(Keys.LENGTH));
            if (secs > 0) c.put(Keys.LENGTH, secs); else c.remove(Keys.LENGTH);
            c.remove(Keys.LENGTH_AUTO);
            if (!before.equals(String.valueOf(c.get(Keys.LENGTH)))) StoreSaves.saveClip(reel, c);
        }
        if (Util.truthy(reel, Keys.FINAL)) reel.put(Keys.FINAL_STALE, true);
    }
}
