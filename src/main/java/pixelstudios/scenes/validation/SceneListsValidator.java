package pixelstudios.scenes.validation;

import pixelstudios.util.Keys;
import pixelstudios.catalog.Deliveries;
import pixelstudios.catalog.Videos;
import pixelstudios.instructions.Styles;
import pixelstudios.scenes.SceneElementFields;
import pixelstudios.store.Store;
import pixelstudios.templates.TemplateElements;
import pixelstudios.templates.TemplateNeeds;
import pixelstudios.util.Util;
import pixelstudios.voices.ProjectVoices;
import java.util.List;
import java.util.Map;

/** Whether the lists a project or video is given (videos, voices, styles, elements, sounds, templates) can be kept. */
public final class SceneListsValidator {
    private SceneListsValidator() {}

    /** Checks a project's or video's template list (templates) and a video's sound block; the problem, or null. */
    public static String error(Map<String, Object> body, boolean video) {
        String badVideos = Videos.listError(body.get(Keys.VIDEOS));   // its Videos (Components → Videos; Defaults for every video → Videos)
        if (badVideos != null) return badVideos;
        String badVoices = ProjectVoices.voicesError(body.get(Keys.VOICES));   // its named voices (Default settings → Voice)
        if (badVoices != null) return badVoices;
        if (!video) { String badStyles = Styles.picksError(body.get(Keys.STYLES)); if (badStyles != null) return badStyles; }   // its creation style (User instructions → Creation style)
        if (body.get(Keys.ELEMENTS) != null) { String bad = TemplateElements.elementsError(body.get(Keys.ELEMENTS), SceneElementFields.MAX_COMPONENT_ELEMENTS, true); if (bad != null) return "elements: " + bad; }   // Components → Elements
        String badDeliveries = Deliveries.chosenError(body.get(Keys.EMOTIONS));   // its own versions of dialogue deliveries
        if (badDeliveries != null) return badDeliveries;
        if (body.get(Keys.AUDIOS) != null) {   // Components → Audio: sounds from Catalog → Audios it uses
            if (!(body.get(Keys.AUDIOS) instanceof List) || Util.list(body.get(Keys.AUDIOS)).size() > 60) return "audios must be a list of at most 60 ids from Catalog → Audios";
            for (Object o : Util.list(body.get(Keys.AUDIOS))) if (!Store.AUDIO.containsKey(String.valueOf(o))) return "there's no audio '" + o + "' in Catalog → Audios";
        }
        if (body.containsKey(Keys.TEMPLATES) && body.get(Keys.TEMPLATES) != null) {
            if (!(body.get(Keys.TEMPLATES) instanceof List)) return "templates must be a list of template ids or names";
            for (Object o : Util.list(body.get(Keys.TEMPLATES))) if (TemplateNeeds.resolve(o) == null) return "No template called “" + o + "”";
        }
        if (body.get(Keys.SOUND) != null && !"".equals(body.get(Keys.SOUND)) && TemplateNeeds.resolveBlock("sound", body.get(Keys.SOUND)) == null) return "sound must be a Sound block";
        return null;
    }
}
