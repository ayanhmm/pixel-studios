package pixelstudios.addons.autopilot.tools;

import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import pixelstudios.catalog.Movements;
import pixelstudios.templates.Templates;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;

/**
 * (2026-12-24, the owner, of two videos: "They don't have movements for characters"; "add a warning sort of check") Scenes where
 * people only stand there, and one gesture used again and again. A warning, never a refusal: the video can be made and built with
 * it. Talking, a face, sliding in stiffly and a gentle bob or swing don't count as something happening; an arm, a leg or the whole body that
 * visibly moves does, and so does a walk, a wave, or a thing that travels (an arrow in flight).
 */
public final class AutopilotStillScenes {
    private AutopilotStillScenes() {}

    public static final String KIND = "Nothing happens";
    /** The least turn (degrees) or shift (% of the part) of a movement that a viewer sees. */
    static final double SEEN_TURN = 12, SEEN_SHIFT = 5;
    /** The least way (% of the frame) a path must go. */
    static final double SEEN_PATH = 6;
    /** From this many scenes on, the same movement is one gesture used again and again. */
    static final int AGAIN = 3;
    private static final Set<String> SMALL_PARTS = Set.of("eyes", "mouth", "brows", "head");
    private static final Set<String> ENTERS = Set.of("walk-in", "wave-hello");   // sliding or popping in stiffly isn't acting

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
            if (enters(Util.str(p, Keys.BLOCK).isBlank() ? all : Util.str(p, Keys.BLOCK)) || travels(p)) return true;
            for (String m : movesOf(p)) if (seen(m)) return true;
        }
        for (Map<String, Object> t : Util.maps(Util.map(cast.get(Keys.THINGS)).get(Keys.ITEMS))) if (travels(t)) return true;
        return false;
    }

    private static String blockOf(Map<String, Object> scene) {
        String own = Util.str(Util.map(scene.get(Keys.OVERRIDES)), "character");
        if (!own.isBlank()) return own;
        String id = Util.str(scene, "template_effective").isBlank() ? Util.str(scene, Keys.TEMPLATE) : Util.str(scene, "template_effective");
        Map<String, Object> t = id.isBlank() ? null : Templates.template(id);
        if (t == null) t = named(Templates.allTemplates(), id);
        return t == null ? "" : Util.str(Util.map(t.get("slots")), "character");
    }

    /** Whether a way of coming in, by its id or (in a document) its name, is one that moves. */
    private static boolean enters(String block) {
        for (String id : ENTERS) {
            Map<String, Object> b = Templates.block(id);
            if (block.equals(id) || b != null && Util.str(b, Keys.NAME).equalsIgnoreCase(block.strip())) return true;
        }
        return false;
    }

    /** The movement of this id or (in a document) this name, or null. */
    private static Map<String, Object> movement(String ref) {
        Map<String, Object> m = Movements.get(ref);
        return m == null ? named(Movements.list(), ref) : m;
    }

    private static Map<String, Object> named(List<Object> all, String name) {
        for (Map<String, Object> x : Util.maps(all)) if (!name.isBlank() && Util.str(x, Keys.NAME).equalsIgnoreCase(name.strip())) return x;
        return null;
    }

    /** Its movements: all the time, and at a moment (not those along a path: a walk is judged by the way it goes). */
    private static Set<String> movesOf(Map<String, Object> p) {
        Set<String> out = new LinkedHashSet<>();
        for (Object m : Util.list(p.get(Keys.MOVES))) out.add(String.valueOf(m));
        for (Map<String, Object> a : Util.maps(p.get(Keys.ACTIONS))) if (!Util.str(a, Keys.MOVE).isBlank()) out.add(Util.str(a, Keys.MOVE));
        return out;
    }

    private static boolean travels(Map<String, Object> x) {
        List<Map<String, Object>> way = Util.maps(Util.map(x.get(Keys.PATH)).get("points"));
        return range(way, "x") >= SEEN_PATH || range(way, "y") >= SEEN_PATH;
    }

    /** Whether a viewer sees this movement; one that isn't in the Catalog can't be judged, so it isn't complained about. */
    static boolean seen(String id) {
        Map<String, Object> m = movement(id);
        if (m == null) return true;
        for (Map<String, Object> s : Util.maps(m.get(Keys.STEPS))) {
            String part = Util.str(s, Keys.PART), kind = Util.str(s, Keys.KIND);
            if (SMALL_PARTS.contains(part)) continue;
            if (kind.equals("spin") || kind.equals("swing") && (part.startsWith("leg") || part.startsWith("wing"))) return true;
            if (!kind.equals("keys")) continue;
            List<Map<String, Object>> keys = Util.maps(s.get(Keys.KEYS));
            for (String turn : List.of("deg", "swing", "twist")) if (range(keys, turn) >= SEEN_TURN) return true;
            for (String shift : List.of("x", "y")) if (range(keys, shift) >= SEEN_SHIFT) return true;
        }
        return false;
    }

    private static double range(List<Map<String, Object>> list, String field) {
        double least = Double.MAX_VALUE, most = -Double.MAX_VALUE;
        for (Map<String, Object> x : list) {
            double v = x.get(field) instanceof Number n ? n.doubleValue() : 0;
            least = Math.min(least, v);
            most = Math.max(most, v);
        }
        return list.isEmpty() ? 0 : most - least;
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
            Map<String, Object> m = movement(id);
            if (n >= AGAIN && m != null && seen(id)) out.add(Util.str(m, Keys.NAME) + " (" + n + " scenes)");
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
