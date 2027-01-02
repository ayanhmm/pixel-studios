package pixelstudios.scenes;

import pixelstudios.config.Lists;
import pixelstudios.store.Records;
import pixelstudios.util.Log;
import pixelstudios.util.Util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * (2027-01-02, the owner: "new-video defaults" in a config file) What a new video and project start from,
 * {@code configs/lists/video-defaults.json}: one list for the page (window.VIDEO_DEFAULTS, videos/voice-style.js) and the
 * server ({@link Records#effective}). Each entry is checked as a video's own setting is ({@link Scenes#videoError}); a wrong one,
 * or one the file hasn't got, keeps its built-in value ({@link Records#BUILT_IN}), and the log says so. The unit tests fail on
 * either ({@code VideoDefaultsTest}).
 */
public final class VideoDefaults {
    private VideoDefaults() {}

    public static final String LIST = "video-defaults";

    /** At start, once the templates and the add-ons are in: the checked defaults go to {@link Records#useDefaults}. */
    public static void load() {
        Map<String, Object> checked = new LinkedHashMap<>();
        for (String p : check(Util.map(Lists.get(LIST).get("defaults")), checked)) Log.warn("Video defaults (configs/lists/video-defaults.json): " + p + "; its built-in value is used");
        Records.useDefaults(checked);
    }

    /** Puts each good entry in {@code good}; what is wrong, one line each. */
    public static List<String> check(Map<String, Object> file, Map<String, Object> good) {
        List<String> out = new ArrayList<>();
        for (String k : file.keySet()) if (!Records.VIDEO_KEYS.contains(k)) out.add("\"" + k + "\" isn't a setting of a video");
        for (String k : Records.VIDEO_KEYS) {
            if (!file.containsKey(k)) { out.add("\"" + k + "\" is missing"); continue; }
            Object v = file.get(k);
            if (v == null) { if (Records.BUILT_IN.get(k) == null) good.put(k, null); else out.add("\"" + k + "\" can't be empty"); continue; }
            Map<String, Object> one = new LinkedHashMap<>();
            one.put(k, v instanceof Number n && Records.BUILT_IN.get(k) instanceof Double ? n.doubleValue() : v);
            String bad = Scenes.videoError(one);
            if (bad != null) out.add("\"" + k + "\": " + bad); else good.put(k, one.get(k));
        }
        return out;
    }
}
