package pixelstudios.scenes.validation;

import pixelstudios.catalog.Videos;
import pixelstudios.instructions.Styles;
import pixelstudios.scenes.SceneElementFields;
import pixelstudios.store.Store;
import pixelstudios.templates.TemplateElements;
import pixelstudios.templates.TemplateNeeds;
import pixelstudios.util.U;
import pixelstudios.voices.ProjectVoices;
import java.util.List;
import java.util.Map;

/** Whether the lists a project or video is given (videos, voices, styles, elements, sounds, templates) can be kept. */
public final class SceneListsValidator {
    private SceneListsValidator() {}

    /** Checks a project's or video's template list (templates) and a video's sound block; the problem, or null. */
    public static String error(Map<String, Object> body, boolean video) {
        String badVideos = Videos.listError(body.get("videos"));   // its Videos (Components → Videos; Defaults for every video → Videos)
        if (badVideos != null) return badVideos;
        String badVoices = ProjectVoices.voicesError(body.get("voices"));   // its named voices (Default settings → Voice)
        if (badVoices != null) return badVoices;
        if (!video) { String badStyles = Styles.picksError(body.get("styles")); if (badStyles != null) return badStyles; }   // its creation style (User instructions → Creation style)
        if (body.get("elements") != null) { String bad = TemplateElements.elementsError(body.get("elements"), SceneElementFields.MAX_COMPONENT_ELEMENTS, true); if (bad != null) return "elements: " + bad; }   // Components → Elements
        if (body.get("audios") != null) {   // Components → Audio: sounds from Catalog → Audios it uses
            if (!(body.get("audios") instanceof List) || U.list(body.get("audios")).size() > 60) return "audios must be a list of at most 60 ids from Catalog → Audios";
            for (Object o : U.list(body.get("audios"))) if (!Store.AUDIO.containsKey(String.valueOf(o))) return "there's no audio '" + o + "' in Catalog → Audios";
        }
        if (body.containsKey("templates") && body.get("templates") != null) {
            if (!(body.get("templates") instanceof List)) return "templates must be a list of template ids or names";
            for (Object o : U.list(body.get("templates"))) if (TemplateNeeds.resolve(o) == null) return "No template called “" + o + "”";
        }
        if (video && body.get("sound") != null && !"".equals(body.get("sound")) && TemplateNeeds.resolveBlock("sound", body.get("sound")) == null) return "sound must be a Sound block";
        return null;
    }
}
