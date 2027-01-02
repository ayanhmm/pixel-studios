package pixelstudios.addons.autopilot.tools;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import pixelstudios.templates.SeenMovements;
import pixelstudios.templates.Templates;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;

/**
 * (2026-12-24, the owner, of two videos: "They don't have movements for characters"; "add a warning sort of check") Scenes where
 * people only stand there, and one gesture used again and again. A warning, never a refusal: the video can be made and built with
 * it. What counts as something happening is the studio's (templates.SeenMovements, since 2027-01-02), shared with the Dragging scene alert.
 */
public final class AutopilotStillScenes {
    private AutopilotStillScenes() {}

    public static final String KIND = "Nothing happens";
    /** From this many scenes on, the same movement is one gesture used again and again. */
    static final int AGAIN = 3;

    /** Which scenes (0 is the first) show people but nothing happens in them. A document's scenes or a video's. */
    static List<Integer> still(List<Map<String, Object>> scenes) {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < scenes.size(); i++) {
            Map<String, Object> s = scenes.get(i);
            if (Util.truthy(Util.map(s.get(Keys.EDIT)), Keys.SKIP) || Util.truthy(Util.map(s.get(Keys.BG)), Keys.VIDEO)) continue;
            if (!Util.list(Util.map(s.get(Keys.IMAGES)).get(Keys.CHARACTERS)).isEmpty() && !acts(s)) out.add(i);
        }
        return out;
    }

    private static boolean acts(Map<String, Object> scene) {
        Map<String, Object> cast = Util.map(scene.get(Keys.CAST));
        List<Map<String, Object>> people = Util.maps(cast.get(Keys.CHARACTERS));
        int shown = Util.list(Util.map(scene.get(Keys.IMAGES)).get(Keys.CHARACTERS)).size();
        String all = blockOf(scene);   // how the scene's people come in, for one with no way of their own
        for (int i = 0; i < shown; i++) {
            Map<String, Object> p = i < people.size() ? people.get(i) : Map.of();
            if (SeenMovements.enters(Util.str(p, Keys.BLOCK).isBlank() ? all : Util.str(p, Keys.BLOCK)) || SeenMovements.travels(p)) return true;
            for (String m : movesOf(p)) if (SeenMovements.seen(m)) return true;
        }
        for (Map<String, Object> t : Util.maps(Util.map(cast.get(Keys.THINGS)).get(Keys.ITEMS))) if (SeenMovements.travels(t)) return true;
        return false;
    }

    private static String blockOf(Map<String, Object> scene) {
        String own = Util.str(Util.map(scene.get(Keys.OVERRIDES)), "character");
        if (!own.isBlank()) return own;
        String id = Util.str(scene, "template_effective").isBlank() ? Util.str(scene, Keys.TEMPLATE) : Util.str(scene, "template_effective");
        Map<String, Object> t = id.isBlank() ? null : Templates.template(id);
        if (t == null) t = SeenMovements.named(Templates.allTemplates(), id);
        return t == null ? "" : Util.str(Util.map(t.get("slots")), "character");
    }

    /** Its movements: all the time, and at a moment (not those along a path: a walk is judged by the way it goes). */
    private static Set<String> movesOf(Map<String, Object> p) {
        Set<String> out = new LinkedHashSet<>();
        for (Object m : Util.list(p.get(Keys.MOVES))) out.add(String.valueOf(m));
        for (Map<String, Object> a : Util.maps(p.get(Keys.ACTIONS))) if (!Util.str(a, Keys.MOVE).isBlank()) out.add(Util.str(a, Keys.MOVE));
        return out;
    }

    /** A gesture (its name) in {@link #AGAIN} scenes or more, with how many: "Hand on heart (4 scenes)". Faces and small idle movements are left out. */
    static List<String> again(List<Map<String, Object>> scenes) {
        Map<String, Integer> in = new LinkedHashMap<>();
        for (Map<String, Object> s : scenes) {
            Set<String> here = new LinkedHashSet<>();
            for (Map<String, Object> p : Util.maps(Util.map(s.get(Keys.CAST)).get(Keys.CHARACTERS))) here.addAll(movesOf(p));
            for (String m : here) in.merge(m, 1, Integer::sum);
        }
        List<String> out = new ArrayList<>();
        in.forEach((id, n) -> {
            Map<String, Object> m = SeenMovements.movement(id);
            if (n >= AGAIN && m != null && SeenMovements.seen(id)) out.add(Util.str(m, Keys.NAME) + " (" + n + " scenes)");
        });
        return out;
    }

    private static final String DO = "give someone in it an action the viewer sees (a hand reaches, someone kneels, falls, walks in or turns away), with a movement made for how they are drawn (front view or side view)";

    /** For a draft: what the writing model should put right; empty when nothing is. */
    static List<String> inDraft(List<Map<String, Object>> scenes) {
        List<String> out = new ArrayList<>(), numbers = new ArrayList<>();
        for (int i : still(scenes)) numbers.add(String.valueOf(i + 1));
        if (!numbers.isEmpty()) out.add("nothing happens in scene(s) " + String.join(", ", numbers) + ", people only stand and talk: in each, " + DO);
        List<String> same = again(scenes);
        if (!same.isEmpty()) out.add(sameText(same));
        return out;
    }

    private static String sameText(List<String> same) { return "the same movement again and again, " + String.join(", ", same) + ": give each scene its own action"; }

    /** A made video's own, shaped like the studio's warnings (never MUST FIX, so they hold nothing back); empty when it can't be read. */
    static List<Map<String, Object>> warnings(String rid) throws IOException {
        var r = AutopilotTools.api("GET", null, "reels", rid);
        return r.status() == 200 ? of(Util.maps(Util.map(r.body()).get(Keys.CLIPS))) : List.of();
    }

    public static List<Map<String, Object>> of(List<Map<String, Object>> clips) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (int i : still(clips)) {
            Map<String, Object> c = clips.get(i);
            if (c.containsKey("template_effective") && Util.str(c, "template_effective").isBlank()) continue;   // made on a video site: what moves in it isn't known here
            out.add(warn(Util.str(c, Keys.NAME).isBlank() ? "Clip " + (i + 1) : Util.str(c, Keys.NAME), Util.str(c, Keys.ID), "People only stand here: " + DO + ". Leave it only if the stillness is meant."));
        }
        List<String> same = again(clips);
        if (!same.isEmpty()) out.add(warn("Whole video", "", "It uses " + sameText(same) + "."));
        return out;
    }

    private static Map<String, Object> warn(String scene, String id, String text) {
        return Util.obj("scene", scene, "scene_id", id, Keys.KIND, KIND, Keys.TEXT, text, "must_fix", false);
    }
}
