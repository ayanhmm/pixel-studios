package pixelstudios.addons.autopilot.validation;

import pixelstudios.addons.autopilot.api.AutopilotKeys;
import pixelstudios.catalog.Story;
import pixelstudios.scenes.Scenes;
import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.templates.TemplateNeeds;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What of a script is kept.
 *
 * A script: {title, project?, script, prompts: [scenes], caption?, youtube_title?, youtube_description?, youtube_tags?,
 * notes?, by?, language?, voice?, subtitles?, template?, music_mood?, maker?, camera?, story_items?: [{kind, name, notes}]}.
 * A scene is a line of text (the idea) or {visual, narration, characters, places, things, on_screen_text, camera, length, maker}
 * (see Scenes).
 */
public final class ScriptCleaner {
    private ScriptCleaner() {}

    public static final List<String> TEXT_FIELDS = List.of("title", "project", "script", "caption", "youtube_title", "youtube_description",
            "youtube_tags", "notes", "by");

    /** Only the known fields, as text; prompts as a list of non-empty lines; an unknown project is dropped. */
    public static Map<String, Object> clean(Map<String, Object> in) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : TEXT_FIELDS) out.put(k, in.get(k) == null ? "" : String.valueOf(in.get(k)).strip());
        if (in.get(AutopilotKeys.YOUTUBE_TAGS) instanceof List<?> tags) {   // a list is fine too
            List<String> t = new ArrayList<>();
            for (Object o : tags) t.add(String.valueOf(o).strip());
            out.put(AutopilotKeys.YOUTUBE_TAGS, String.join(", ", t));
        }
        List<Object> prompts = new ArrayList<>();
        Object raw = in.get(in.containsKey(Keys.PROMPTS) ? "prompts" : "scenes");
        if (raw instanceof String s) raw = List.of((Object[]) s.split("\n"));
        for (Object o : Util.list(raw)) {
            Object sc = Scenes.cleanScene(o);
            if (sc != null) prompts.add(sc);
        }
        out.put(Keys.PROMPTS, prompts);
        for (String k : Records.VIDEO_KEYS)   // the video's settings: only ones that are fine (the rest come from the project)
            if (in.get(k) != null && !"".equals(in.get(k)) && Scenes.videoError(Util.obj(k, in.get(k))) == null)
                out.put(k, k.equals("template") ? TemplateNeeds.resolve(in.get(k)) : in.get(k) instanceof String s ? s.strip() : in.get(k));
        List<Object> items = new ArrayList<>();
        for (Object o : Util.list(in.get(in.containsKey(Keys.IMAGES) ? "images" : "story_items"))) {   // story_items: the older name
            Map<String, Object> x = Util.map(o);
            if (Util.str(x, Keys.NAME).isBlank()) continue;
            items.add(Util.obj(Keys.KIND, Story.KINDS.contains(Util.str(x, Keys.KIND)) ? Util.str(x, Keys.KIND) : "character", Keys.NAME, Util.str(x, Keys.NAME).strip(), Keys.NOTES, Util.str(x, Keys.NOTES).strip()));
        }
        if (!items.isEmpty()) out.put(Keys.IMAGES, items);
        if (!Store.PROJECTS.containsKey(Util.str(out, Keys.PROJECT))) {
            if (!Util.str(out, Keys.PROJECT).isEmpty()) out.put(AutopilotKeys.PROJECT_UNKNOWN, Util.str(out, Keys.PROJECT));
            out.put(Keys.PROJECT, "");
        }
        return out;
    }
}
