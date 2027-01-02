package pixelstudios.scenes;

import pixelstudios.util.Keys;
import pixelstudios.templates.TemplateElements;
import pixelstudios.voices.ProjectVoices;
import pixelstudios.templates.TemplateNeeds;
import pixelstudios.catalog.Deliveries;
import pixelstudios.catalog.Videos;
import pixelstudios.instructions.Instructions;
import pixelstudios.instructions.Styles;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** A project's, video's and scene's elements. */
public final class SceneElementFields {
    // ------------------------------------------------------------ project, video and scene fields
    public static void applyLists(Map<String, Object> target, Map<String, Object> body, boolean video) {
        Deliveries.applyChosen(target, body);   // its own versions of dialogue deliveries
        Videos.applyList(target, body);
        if (body.containsKey(Keys.VOICES)) {
            Object before = target.get(Keys.VOICES);
            List<Object> vs = ProjectVoices.cleanVoices(body.get(Keys.VOICES)); if (vs.isEmpty()) target.remove(Keys.VOICES); else target.put(Keys.VOICES, vs);
            ProjectVoices.remakeHeard(target, before, video);   // (2026-12-29) a voice heard differently now: its scenes' voices need remaking
        }
        if (!video && body.containsKey(Keys.STYLES)) { Map<String, Object> st = Styles.cleanPicks(body.get(Keys.STYLES)); if (st.isEmpty()) target.remove(Keys.STYLES); else target.put(Keys.STYLES, st); Instructions.writeText(); }   // its instructions file (agents read its picks there)
        if (body.containsKey(Keys.ELEMENTS)) { List<Object> els = body.get(Keys.ELEMENTS) == null ? List.of() : TemplateElements.elementsClean(body.get(Keys.ELEMENTS)); if (els.isEmpty()) target.remove(Keys.ELEMENTS); else target.put(Keys.ELEMENTS, els); }   // Components → Elements
        if (body.containsKey(Keys.AUDIOS)) {
            List<Object> ids = new ArrayList<>();
            for (Object o : Util.list(body.get(Keys.AUDIOS))) if (!ids.contains(String.valueOf(o))) ids.add(String.valueOf(o));
            if (ids.isEmpty()) target.remove(Keys.AUDIOS); else target.put(Keys.AUDIOS, ids);
        }
        if (body.containsKey(Keys.TEMPLATES)) {
            List<Object> ids = new ArrayList<>();
            for (Object o : Util.list(body.get(Keys.TEMPLATES))) { String id = TemplateNeeds.resolve(o); if (id != null && !ids.contains(id)) ids.add(id); }
            if (ids.isEmpty()) target.remove(Keys.TEMPLATES); else target.put(Keys.TEMPLATES, ids);
        }
        if (body.containsKey(Keys.SOUND)) {
            String id = TemplateNeeds.resolveBlock("sound", body.get(Keys.SOUND));
            if (id == null) target.remove(Keys.SOUND); else target.put(Keys.SOUND, id);
        }
    }

    /** A project's or video's own elements (Components → Elements, 2026-12-01): ready ones its scenes pick from, each with a name. */
    public static final int MAX_COMPONENT_ELEMENTS = pixelstudios.config.Limits.value("component-elements");   // configs/lists/limits.json
}
