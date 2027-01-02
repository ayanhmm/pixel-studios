package pixelstudios.scenes;

import pixelstudios.store.Records;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import testsupport.helpers.TestEnvironment;
import testsupport.helpers.Text;

import java.util.LinkedHashMap;
import java.util.Map;

import static testsupport.helpers.Check.check;

/**
 * Unit tests (2027-01-02): video-defaults.json holds every setting of a video, each with the value the server (Records'
 * DEFAULTS) and the page (SS_DEFAULTS in videos/voice-style.js) had; each passes the same check as a video's own setting; a
 * wrong or missing one keeps its built-in value; the page no longer writes them itself.
 */
public final class VideoDefaultsTest {
    private VideoDefaultsTest() {}

    /** The old defaults, as the server had them (the page's were the same, less music_mood and the video style). */
    static final Map<String, Object> BEFORE = Util.obj("language", "", "voice", "", "subtitles", null, "template", "", "music_mood", "",
            "maker", "site", "camera", "", "voice_style", "plain", "voice_model", "", "voice_volume", 100.0, "loudness", "off", "video_checks", "off",
            "equaliser", "off", "auto_ducking", "off", "video_style", "", "video_style_settings", null);

    public static void run() {
        Map<String, Object> file = Util.map(Util.map(Json.parse(Text.read(TestEnvironment.ROOT.resolve("src/main/resources/configs/lists/video-defaults.json")))).get("defaults"));
        check(file.keySet().equals(new java.util.LinkedHashSet<>(Records.VIDEO_KEYS)), "every setting of a video has its default, and nothing else", file.keySet());
        Map<String, Object> good = new LinkedHashMap<>();
        check(VideoDefaults.check(file, good).isEmpty(), "video-defaults.json", VideoDefaults.check(file, new LinkedHashMap<>()));
        check(good.equals(BEFORE), "the defaults are the old ones", good);
        check(Records.BUILT_IN.equals(BEFORE), "the built-in ones are the old ones", Records.BUILT_IN);

        Map<String, Object> wrong = new LinkedHashMap<>(file);
        wrong.put("voice_volume", 900); wrong.put("loudness", "loud"); wrong.put("maker", null); wrong.remove("camera"); wrong.put("colour", "red");
        Map<String, Object> g2 = new LinkedHashMap<>();
        check(VideoDefaults.check(wrong, g2).size() == 5, "a wrong, empty, missing or unknown entry is named", VideoDefaults.check(wrong, new LinkedHashMap<>()));
        Records.useDefaults(g2);
        check(Records.defaults().equals(BEFORE), "and each keeps its built-in value", Records.defaults());
        Map<String, Object> lower = new LinkedHashMap<>(file);
        lower.put("voice_volume", 150); lower.put("loudness", "normal");
        Map<String, Object> g3 = new LinkedHashMap<>();
        check(VideoDefaults.check(lower, g3).isEmpty(), "other good values are taken");
        Records.useDefaults(g3);
        check(Records.effective(null, null).get("voice_volume").equals(150.0) && "normal".equals(Records.effective(Map.of(), Map.of()).get("loudness")), "a new video starts from them");
        check("off".equals(Records.effective(Map.of("loudness", "off"), null).get("loudness")), "the project's own setting still wins");
        Records.useDefaults(good);

        String page = Text.read(TestEnvironment.ROOT.resolve("static/js/videos/voice-style.js"));
        check(!page.contains("voice_style: \"plain\"") && page.contains("window.VIDEO_DEFAULTS"), "the page reads them and doesn't write them again");
    }
}
