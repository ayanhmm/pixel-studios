package pixelstudios.scenes;

import pixelstudios.templates.TemplateElements;
import pixelstudios.voices.ProjectVoices;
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
