package pixelstudios.scenes;

import pixelstudios.templates.TemplateElements;
import pixelstudios.voices.ProjectVoices;
import pixelstudios.store.Store;
import pixelstudios.templates.TemplateNeeds;
import pixelstudios.catalog.Videos;
import pixelstudios.instructions.Instructions;
import pixelstudios.instructions.Styles;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A project's, video's and scene's elements. */
public final class SceneElementFields {
    // ------------------------------------------------------------ project, video and scene fields
    /** Checks a project's or video's template list (templates) and a video's sound block; the problem, or null. */
    public static String listsError(Map<String, Object> body, boolean video) {
        String badVideos = Videos.listError(body.get("videos"));   // its Videos (Components → Videos; Defaults for every video → Videos)
        if (badVideos != null) return badVideos;
        String badVoices = ProjectVoices.voicesError(body.get("voices"));   // its named voices (Default settings → Voice)
        if (badVoices != null) return badVoices;
        if (!video) { String badStyles = Styles.picksError(body.get("styles")); if (badStyles != null) return badStyles; }   // its creation style (User instructions → Creation style)
        if (body.get("elements") != null) { String bad = TemplateElements.elementsError(body.get("elements"), MAX_COMPONENT_ELEMENTS, true); if (bad != null) return "elements: " + bad; }   // Components → Elements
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

    public static void applyLists(Map<String, Object> target, Map<String, Object> body, boolean video) {
        Videos.applyList(target, body);
        if (body.containsKey("voices")) { List<Object> vs = ProjectVoices.cleanVoices(body.get("voices")); if (vs.isEmpty()) target.remove("voices"); else target.put("voices", vs); }
        if (!video && body.containsKey("styles")) { Map<String, Object> st = Styles.cleanPicks(body.get("styles")); if (st.isEmpty()) target.remove("styles"); else target.put("styles", st); Instructions.writeText(); }   // its instructions file (agents read its picks there)
        if (body.containsKey("elements")) { List<Object> els = body.get("elements") == null ? List.of() : TemplateElements.elementsClean(body.get("elements")); if (els.isEmpty()) target.remove("elements"); else target.put("elements", els); }   // Components → Elements
        if (body.containsKey("audios")) {
            List<Object> ids = new ArrayList<>();
            for (Object o : U.list(body.get("audios"))) if (!ids.contains(String.valueOf(o))) ids.add(String.valueOf(o));
            if (ids.isEmpty()) target.remove("audios"); else target.put("audios", ids);
        }
        if (body.containsKey("templates")) {
            List<Object> ids = new ArrayList<>();
            for (Object o : U.list(body.get("templates"))) { String id = TemplateNeeds.resolve(o); if (id != null && !ids.contains(id)) ids.add(id); }
            if (ids.isEmpty()) target.remove("templates"); else target.put("templates", ids);
        }
        if (video && body.containsKey("sound")) {
            String id = TemplateNeeds.resolveBlock("sound", body.get("sound"));
            if (id == null) target.remove("sound"); else target.put("sound", id);
        }
    }

    /** A project's or video's own elements (Components → Elements, 2026-12-01): ready ones its scenes pick from, each with a name. */
    public static final int MAX_COMPONENT_ELEMENTS = 40;
}
