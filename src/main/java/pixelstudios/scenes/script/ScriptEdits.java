package pixelstudios.scenes.script;

import pixelstudios.scenes.CaptionWords;
import pixelstudios.scenes.Scenes;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What a script edited by hand changes in the scenes (2026-12-31, owner: "the link should be two-way, not one-way"). Nothing is
 * changed here: the plan says which scenes get which fields, which are new and which are gone; videos.service.ScriptServiceImpl does it.
 */
public final class ScriptEdits {
    private ScriptEdits() {}

    /** One scene of the edited script, in its order. id: the scene, null for a new one; change: the fields to send, empty when it says the same. */
    public record Want(String id, Map<String, Object> change) {}

    /** gone: the ids of the scenes whose heading was taken out. */
    public record Plan(List<Want> scenes, List<String> gone) {}

    /** make: headings no scene has yet become scenes too, also in a video with none. */
    public static Plan plan(Map<String, Object> reel, String text, boolean make) {
        List<SceneSaid> scenes = SceneSaid.of(reel);
        List<Map<String, Object>> clips = Util.maps(reel.get(Keys.CLIPS));
        ScriptText next = new ScriptText(text);
        List<Want> out = new ArrayList<>();
        if (next.blocks.isEmpty() || scenes.isEmpty() && !make) {   // no headings: its scenes stay as they are
            for (SceneSaid s : scenes) out.add(new Want(s.id(), Map.of()));
            return new Plan(out, List.of());
        }
        ScriptText shown = new ScriptText(SceneScript.shown(reel));
        Map<String, ScriptBlock> of = ScriptWriter.match(shown, scenes);
        Map<ScriptBlock, ScriptBlock> from = BlockMatch.pairs(shown.blocks, next.blocks);
        List<String> gone = new ArrayList<>(scenes.stream().map(SceneSaid::id).toList());
        for (ScriptBlock b : next.blocks) {
            ScriptBlock was = from.get(b);
            int at = -1;
            for (int i = 0; was != null && i < scenes.size(); i++) if (of.get(scenes.get(i).id()) == was) at = i;
            if (at >= 0) {
                gone.remove(scenes.get(at).id());
                out.add(new Want(scenes.get(at).id(), changes(clips.get(at), scenes.get(at), was.read("", false), b.read("", false))));
            } else if (was == null || make) out.add(new Want(null, fresh(b)));   // else a heading that had no scene before either
        }
        return new Plan(out, gone);
    }

    /** A new scene from a piece of a script: its labelled lines, or, with none, spoken words under a heading and an idea without one. */
    public static Map<String, Object> piece(String part) {
        ScriptText t = new ScriptText(part.strip());
        if (!t.blocks.isEmpty()) return fresh(t.blocks.get(0));
        ScriptBlock b = new ScriptBlock("Scene 1");
        b.lines.addAll(List.of(part.strip().split("\n")));
        return b.labelled() ? fresh(b) : new LinkedHashMap<>(Util.obj(Keys.PROMPT, SceneSaid.flat(part)));
    }

    private static Map<String, Object> fresh(ScriptBlock b) {
        SceneSaid none = SceneSaid.one(Map.of()), n = b.read("", !b.labelled());
        Map<String, Object> m = changes(Map.of(), none, none, n);
        m.putIfAbsent(Keys.PROMPT, "");
        return m;
    }

    /** Only what the edit changed, and what the script says that the scene never had. */
    private static Map<String, Object> changes(Map<String, Object> clip, SceneSaid has, SceneSaid shown, SceneSaid next) {
        Map<String, Object> m = new LinkedHashMap<>();
        word(m, Keys.NAME, next.title(), shown.title(), has.title(), Scenes.MAX_NAME);
        word(m, Keys.PROMPT, next.visual(), shown.visual(), has.visual(), Scenes.MAX_PROMPT);
        word(m, Keys.ON_SCREEN_TEXT, next.text(), shown.text(), has.text(), 300);
        boolean never = has.say().isEmpty() && !next.say().isEmpty() && !CaptionWords.own(clip);
        if (never || !next.lines().equals(shown.lines())) SpokenEdit.put(m, clip, next.lines());
        return m;
    }

    private static void word(Map<String, Object> m, String key, String next, String shown, String has, int most) {
        if (next.equals(has)) return;
        if (!next.equals(shown) || has.isEmpty() && next.length() <= most) m.put(key, next);
    }
}
