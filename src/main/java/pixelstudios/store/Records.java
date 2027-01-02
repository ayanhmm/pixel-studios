package pixelstudios.store;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.Map;
import java.util.List;
import java.util.LinkedHashMap;

/** Small questions about saved projects and videos, asked from everywhere. */
public final class Records {
    private Records() {}

    /** A project's own shape (what is posted) is one of these; extra crop versions may use any of SIZES. */
    public static final List<String> MAIN_FORMATS = List.of("vertical", "landscape");
    public static final List<String> UPLOADING = List.of("queued", "creating container", "uploading video",
            "instagram is processing", "publishing", "starting upload");
    /** A video's project, as that video sees it: the project's settings, except the ones that changed after the video was
     *  made, which it keeps as they were then (reel.frozen = {field: {v: value}}). Read only: never save what this returns. */
    public static Map<String, Object> project(Map<String, Object> reel) {
        Map<String, Object> p = Store.PROJECTS.getOrDefault(Util.str(reel, Keys.PROJECT), new LinkedHashMap<>());
        Map<String, Object> frozen = Util.map(reel == null ? null : reel.get(Keys.FROZEN));
        if (frozen.isEmpty()) return p;
        Map<String, Object> out = new LinkedHashMap<>(p);
        for (Map.Entry<String, Object> e : frozen.entrySet()) {
            Object v = Util.map(e.getValue()).get(Keys.V);
            if (v == null) out.remove(e.getKey()); else out.put(e.getKey(), v);
        }
        return out;
    }
    public static String projectFormat(Map<String, Object> project) {
        String f = Util.str(project, Keys.FORMAT);
        return MAIN_FORMATS.contains(f) ? f : "vertical";
    }
    public static boolean isUploading(String status) { return UPLOADING.contains(status) || status.startsWith("uploading"); }
    public static Map<String, Object> findClip(Map<String, Object> reel, String cid) {
        for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS))) if (Util.str(c, Keys.ID).equals(cid)) return c;
        return null;
    }

    /* Settings a video has, each defaulting to its project's. */
    /** (2026-12-02, asked by the script session for the owner: the narrator came out at about -27 dB) voice_volume: how loud the
     *  scenes' voices are mixed, 50–300 %; loudness: "off" or "normal" (the finished sound levelled to about -16 LUFS); (2026-12-14) video_checks: "off" or "on" (the
     *  compiled video measured after each Compile, FinishedChecks); (2026-12-18) equaliser: "off" or an equaliser's id (the whole
     *  sound through the voice studio add-on's equaliser; without the add-on the setting stays and isn't applied); (2026-12-18)
     *  auto_ducking: "off" or "on" (the music drops under the voice by itself in the sound mix, through the voice studio
     *  add-on's equaliser hook; without the add-on the setting stays and isn't applied); (2026-12-27) video_style: "" (none) or a
     *  video style's id, and video_style_settings: {setting: value} for it (the video styles add-on draws it; without the add-on both stay,
     *  and scenes are drawn without a style). */
    public static final List<String> VIDEO_KEYS = List.of("language", "voice", "subtitles", "template", "music_mood", "maker", "camera", "voice_style", "voice_model", "voice_volume", "loudness", "video_checks", "equaliser", "auto_ducking", "video_style", "video_style_settings");
    /** The studio's defaults as they were built in (2027-01-02: now in {@code configs/lists/video-defaults.json}): what a setting
     *  takes when the file's entry is missing or wrong ({@code scenes.VideoDefaults} checks each one at start). */
    public static final Map<String, Object> BUILT_IN = java.util.Collections.unmodifiableMap(Util.obj(Keys.LANGUAGE, "", Keys.VOICE, "", Keys.SUBTITLES, null, Keys.TEMPLATE, "", Keys.MUSIC_MOOD, "", Keys.MAKER, "site", Keys.CAMERA, "", Keys.VOICE_STYLE, "plain", Keys.VOICE_MODEL, "", Keys.VOICE_VOLUME, 100.0, Keys.LOUDNESS, "off", Keys.VIDEO_CHECKS, "off", Keys.EQUALISER, "off", Keys.AUTO_DUCKING, "off", Keys.VIDEO_STYLE, "", Keys.VIDEO_STYLE_SETTINGS, null));
    private static volatile Map<String, Object> defaults = BUILT_IN;
    /** The defaults every new video and project starts from, as checked at start (the built-in ones until then). */
    public static Map<String, Object> defaults() { return defaults; }
    /** (at start, scenes.VideoDefaults) the checked defaults from the file; a key it hasn't got keeps its built-in value. */
    public static void useDefaults(Map<String, Object> checked) {
        Map<String, Object> out = new LinkedHashMap<>(BUILT_IN);
        for (String k : VIDEO_KEYS) if (checked.containsKey(k)) out.put(k, checked.get(k));
        defaults = java.util.Collections.unmodifiableMap(out);
    }
    /** What applies to a video: its own settings, else its project's, else the studio's defaults. */
    public static Map<String, Object> effective(Map<String, Object> project, Map<String, Object> reel) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : VIDEO_KEYS) {
            Object v = reel != null && reel.get(k) != null ? reel.get(k) : project != null && project.get(k) != null ? project.get(k) : defaults.get(k);
            out.put(k, v);
        }
        return out;
    }
}
