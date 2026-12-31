package pixelstudios.videos.validation;

import pixelstudios.util.Keys;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.addons.AddOnData;
import pixelstudios.catalog.Alerts;
import pixelstudios.catalog.Brand;
import pixelstudios.scenes.Scenes;
import pixelstudios.scenes.validation.SceneListsValidator;
import pixelstudios.util.Util;
import pixelstudios.videos.AudioMix;
import pixelstudios.videos.Model;
import java.util.List;
import java.util.Map;

/** Whether what is sent for a new video, or an edit of one, can be kept. */
public final class VideoBodyValidator {
    private VideoBodyValidator() {}

    /** A new video: the 400 message, or null. */
    public static String newError(Map<String, Object> body) {
        String badText = VideoTextValidator.reelTextError(body, true);
        if (badText != null) return badText + ".";
        String stage = body.containsKey(Keys.STAGE) ? Util.str(body, Keys.STAGE) : "making";
        if (!List.of("script", "making").contains(stage)) return "stage must be 'script' or 'making'";
        List<Object> scenes = Util.list(body.get(body.containsKey(Keys.SCENES) ? "scenes" : "prompts"));
        String badScene = Scenes.scenesError(scenes, body.get(Keys.IMAGES));
        if (badScene == null) badScene = Scenes.videoError(body);
        if (badScene == null) badScene = SceneListsValidator.error(body, true);
        return badScene;
    }

    /** An edit of a video: the 400 message, or null. */
    public static String editError(Map<String, Object> body) {
        String badText = VideoTextValidator.reelTextError(body, false);
        if (badText != null) return badText + ".";
        if (body.get(Keys.STAGE) != null && !List.of("script", "making").contains(Util.str(body, Keys.STAGE)))
            return "stage must be 'script' or 'making'";
        if (body.get(Keys.CROP) != null) {   // one crop for every clip of this video ("the same size"), null = the project's
            String bad = Model.cropError(Util.map(body.get(Keys.CROP)));
            if (bad != null) return "Crop: " + bad;
        }
        String badAlerts = Alerts.error(body.get(Alerts.FIELD));   // (2026-12-29)
        if (badAlerts != null) return badAlerts;
        String badMark = Brand.error(body.get(Keys.BRAND));
        if (badMark != null) return "Watermark: " + badMark;
        String badAudio = AudioMix.audioError(body.get(Keys.AUDIO));
        if (badAudio != null) return "Audio: " + badAudio;
        String badBg = AudioMix.backgroundError(body.get(Keys.BACKGROUND_MUSIC));
        if (badBg != null) return "Video music: " + badBg;
        if (body.get(VideoKeys.SCENES_SILENT) != null && !(body.get(VideoKeys.SCENES_SILENT) instanceof Boolean)) return "scenes_silent must be true or false";
        String badVideo = Scenes.videoError(body);
        if (badVideo == null) badVideo = SceneListsValidator.error(body, true);
        if (badVideo != null) return badVideo;
        // (code review 2026-12-08 #12) every check before the first change: a refused edit changes nothing
        for (String f : AddOnData.videoFields()) if (body.containsKey(f) && body.get(f) != null) {   // (2026-12-09) an add-on's own field of a video (the cover maker's cover)
            String badF = AddOnData.videoFieldError(f, body.get(f));
            if (badF != null) return badF;
        }
        if (body.containsKey(Keys.CAPTIONS) && body.get(Keys.CAPTIONS) != null && !List.of("none", "site").contains(Util.str(body, Keys.CAPTIONS)))
            return "captions must be \"none\", \"site\" or null (the project's choice)";
        if (body.get(VideoKeys.POSTED) != null) {
            Object pv = body.get(VideoKeys.POSTED);
            Map<String, Object> pm = Util.map(pv);
            String where = Util.str(pm, Keys.WHERE).strip(), url = Util.str(pm, Keys.URL).strip();
            if (!(pv instanceof Map) || where.length() > 60 || (!url.isEmpty() && !url.matches("https?://\\S{3,500}"))) return "posted is {where?: at most 60 characters, url?: https://…} or null";
        }
        return null;
    }
}
