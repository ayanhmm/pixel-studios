package pixelstudios.videos.validation;

import pixelstudios.addons.AddOnData;
import pixelstudios.catalog.Brand;
import pixelstudios.projects.validation.ProjectValidator;
import pixelstudios.scenes.Scenes;
import pixelstudios.scenes.validation.SceneListsValidator;
import pixelstudios.util.U;
import pixelstudios.videos.AudioMix;
import pixelstudios.videos.Model;
import java.util.List;
import java.util.Map;

/** Whether what is sent for a new video, or an edit of one, can be kept. */
public final class VideoBodyValidator {
    private VideoBodyValidator() {}

    /** A new video: the 400 message, or null. */
    public static String newError(Map<String, Object> body) {
        String badText = ProjectValidator.reelTextError(body, true);
        if (badText != null) return badText + ".";
        String stage = body.containsKey("stage") ? U.str(body, "stage") : "making";
        if (!List.of("script", "making").contains(stage)) return "stage must be 'script' or 'making'";
        List<Object> scenes = U.list(body.get(body.containsKey("scenes") ? "scenes" : "prompts"));
        String badScene = Scenes.scenesError(scenes, body.get("images"));
        if (badScene == null) badScene = Scenes.videoError(body);
        if (badScene == null) badScene = SceneListsValidator.error(body, true);
        return badScene;
    }

    /** An edit of a video: the 400 message, or null. */
    public static String editError(Map<String, Object> body) {
        String badText = ProjectValidator.reelTextError(body, false);
        if (badText != null) return badText + ".";
        if (body.get("stage") != null && !List.of("script", "making").contains(U.str(body, "stage")))
            return "stage must be 'script' or 'making'";
        if (body.get("crop") != null) {   // one crop for every clip of this video ("the same size"), null = the project's
            String bad = Model.cropError(U.map(body.get("crop")));
            if (bad != null) return "Crop: " + bad;
        }
        String badMark = Brand.error(body.get("brand"));
        if (badMark != null) return "Watermark: " + badMark;
        String badAudio = AudioMix.audioError(body.get("audio"));
        if (badAudio != null) return "Audio: " + badAudio;
        String badBg = AudioMix.backgroundError(body.get("background_music"));
        if (badBg != null) return "Background music: " + badBg;
        String badVideo = Scenes.videoError(body);
        if (badVideo == null) badVideo = SceneListsValidator.error(body, true);
        if (badVideo != null) return badVideo;
        // (code review 2026-12-08 #12) every check before the first change: a refused edit changes nothing
        for (String f : AddOnData.videoFields()) if (body.containsKey(f) && body.get(f) != null) {   // (2026-12-09) an add-on's own field of a video (the cover maker's cover)
            String badF = AddOnData.videoFieldError(f, body.get(f));
            if (badF != null) return badF;
        }
        if (body.containsKey("captions") && body.get("captions") != null && !List.of("none", "site").contains(U.str(body, "captions")))
            return "captions must be \"none\", \"site\" or null (the project's choice)";
        if (body.get("posted") != null) {
            Object pv = body.get("posted");
            Map<String, Object> pm = U.map(pv);
            String where = U.str(pm, "where").strip(), url = U.str(pm, "url").strip();
            if (!(pv instanceof Map) || where.length() > 60 || (!url.isEmpty() && !url.matches("https?://\\S{3,500}"))) return "posted is {where?: at most 60 characters, url?: https://…} or null";
        }
        return null;
    }
}
