package pixelstudios.catalog;

import pixelstudios.util.Ranges;
import pixelstudios.store.Store;
import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Rigged pictures and their movements. */
public final class LibraryRigs {
    // ------------------------------------------------------------ rigged pictures (2026-11-30)
    /** When a picture is added: an SVG drawing with named parts (ps-head, ps-arm-l…) is rigged, and tagged "rigged", so
     *  a filter or an agent finds it. (A tag added by hand later is checked in POST /images/<id>.) True when it changed. */
    public static boolean syncRig(Map<String, Object> e) {
        boolean changed = false;
        if (U.str(e, "file").toLowerCase(Locale.ROOT).endsWith(".svg") && U.str(e, "lottie").isEmpty()) {
            List<String> rig;
            try { rig = Images.rigParts(Files.readString(Config.UD.resolve(U.str(e, "file")))); } catch (IOException | RuntimeException x) { rig = null; }
            if (rig != null) {
                if (rig.isEmpty() && e.containsKey("rig")) { e.remove("rig"); changed = true; }
                else if (!rig.isEmpty() && !rig.equals(U.list(e.get("rig")))) { e.put("rig", new ArrayList<Object>(rig)); changed = true; }
            }
        }
        List<Object> tags = new ArrayList<>(U.list(e.get("tags")));
        boolean rigged = !U.list(e.get("rig")).isEmpty(), has = tags.contains("rigged");
        if (rigged && !has && tags.size() < 12) { tags.add("rigged"); e.put("tags", tags); changed = true; }
        if (!rigged && has) { tags.remove("rigged"); e.put("tags", tags); changed = true; }
        return changed;
    }


    /** What a rigged picture does in scenes, as the owner set it (✎ Edit → Movements): {moves: {<action>: {on?, speed?,
     *  amount?, part?, note?}}, custom: [{name, part, kind, amount?, speed?, note?}]}. Built-in actions: talk, blink,
     *  nod, wave, walk, idle (a part's own loop: tail, wings…). A custom move loops a part all through the scene. */

    /** Can it be cropped to {x, y, w, h} (parts of 1)? Pictures in Catalog → Images only, see-through SVG or PNG,
     *  not rigged (its parts' pivots would move), not a place or background (they fill the frame). */
    public static String cropError(Map<String, Object> e, Map<String, Object> body) {
        double x = U.num(body, "x"), y = U.num(body, "y"), w = U.num(body, "w"), h = U.num(body, "h");
        if (!(body.get("w") instanceof Number) || !(body.get("h") instanceof Number) || x < 0 || y < 0 || w < 0.02 || h < 0.02 || x + w > 1.0001 || y + h > 1.0001) return "the box is {x, y, w, h} in parts of the picture";
        String file = U.str(e, "file").toLowerCase(Locale.ROOT);
        if (!file.startsWith("media/images/library/")) return "only pictures in Catalog → Images are cropped";
        if (!U.str(e, "lottie").isEmpty() || !(file.endsWith(".svg") || file.endsWith(".png"))) return "only SVG and PNG pictures are cropped";
        if (!U.list(e.get("rig")).isEmpty()) return "rigged pictures aren't cropped (their parts turn about fixed points): they're measured instead";
        for (Object t : U.list(e.get("tags"))) if (List.of("place", "background").contains(String.valueOf(t))) return "places and backgrounds aren't cropped";
        for (Object t : U.list(e.get("tags"))) if (String.valueOf(t).equals("component")) return "components aren't cropped (they're drawn where they sit on a character: clothes, a hat, a beard)";
        if (Boolean.FALSE.equals(e.get("transparent"))) return "it has a background, so it isn't cropped";
        return null;
    }

    /** Why these Movements can't be a picture's of this type (Movements.pictureType), or null. */
    public static String movesError(Object v, String pictureType) {
        String bad = movesError(v);
        if (bad != null || v == null) return bad;
        Map<String, Object> m = U.map(v);
        if (m.get("pose") != null) { String badP = Poses.pickError(m.get("pose"), pictureType); if (badP != null) return "moves.pose: " + badP + "."; }   // (2026-12-09) a pose from Catalog → Templates → Poses
        if (U.map(m.get("moves")).isEmpty() && U.list(m.get("custom")).isEmpty()) return null;
        if (pictureType.isEmpty()) return "This picture isn't rigged (it has no named parts), so it does no movements.";
        for (Object o : U.list(m.get("custom"))) {
            Map<String, Object> c = U.map(o), mv = c.containsKey("movement") ? Movements.get(U.str(c, "movement")) : null;
            String noTip = Movements.typeTurnError(c.get("steps"), pictureType);   // (2026-12-09) a drawn picture's own steps can't tip forward
            if (noTip != null) return noTip + ".";
            if (mv == null) continue;
            String wrong = Movements.typeError(mv, pictureType);
            if (wrong != null) return wrong + ".";
        }
        for (Object a : U.map(m.get("moves")).values()) { String noTip = Movements.typeTurnError(U.map(a).get("steps"), pictureType); if (noTip != null) return noTip + "."; }
        return null;
    }

    public static String movesError(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "moves must be {moves: {action: {…}}, custom: [...]}";
        Map<String, Object> m = U.map(v);
        for (String k : m.keySet()) if (!List.of("moves", "custom", "pose").contains(k)) return "moves: unknown part '" + k + "' (moves, custom, pose)";
        for (var e : U.map(m.get("moves")).entrySet()) {
            if (!Movements.ACTIONS.contains(e.getKey())) return "moves: '" + e.getKey() + "' isn't one of " + Movements.ACTIONS;
            String bad = moveError(U.map(e.getValue()), false);
            if (bad != null) return "moves." + e.getKey() + ": " + bad;
            if (U.map(e.getValue()).get("steps") != null) { String badS = Movements.stepsError(U.map(e.getValue()).get("steps")); if (badS != null) return "moves." + e.getKey() + " (its own way): " + badS; }
        }
        if (m.get("custom") != null && !(m.get("custom") instanceof List)) return "moves.custom must be a list";
        if (U.list(m.get("custom")).size() > 60) return "at most 60 moves of your own (a scene's elements' and its timeline's included)";
        for (Object o : U.list(m.get("custom"))) {
            Map<String, Object> c = U.map(o);
            if (c.containsKey("movement")) {   // one of Catalog → Templates → Movements
                Map<String, Object> mv = Movements.get(U.str(c, "movement"));
                if (mv == null) return "there's no movement '" + U.str(c, "movement") + "' in Catalog → Templates → Movements";
                if (U.truthy(mv, "action")) return "“" + U.str(mv, "name") + "” is one of the built-in actions: set it in moves." + U.str(mv, "action");
                if (c.get("steps") != null) { String badS = Movements.stepsError(c.get("steps")); if (badS != null) return U.str(mv, "name") + " (its own way): " + badS; }
                String bad = moveError(c, true);
                if (bad != null) return U.str(mv, "name") + ": " + bad;
                continue;
            }
            if (U.str(c, "name").isBlank() || U.str(c, "name").length() > 40) return "each move of your own needs a name of at most 40 characters (or a movement from the catalog)";
            if (!Movements.KINDS.contains(U.str(c, "kind"))) return "a move's kind is one of " + Movements.KINDS;
            if (!U.str(c, "part").matches(Movements.PART_RE)) return "a move names one of the drawing's parts (e.g. tail, arm-l)";
            String bad = moveError(c, true);
            if (bad != null) return U.str(c, "name") + ": " + bad;
        }
        return null;
    }
    /** A movement's sounds (2026-12-01): [{audio, when: start | each | end, every?: 1–20, offset?: -5–30 s, volume?: 0–300}], at most 4. */
    static String moveSfxError(Object v) {
        if (v == null) return null;
        if (!(v instanceof List) || U.list(v).size() > 4) return "sfx is a list of at most 4 sounds {audio, when, every?, offset?, volume?}";
        for (Object o : U.list(v)) {
            if (!(o instanceof Map)) return "each sound is {audio, when, every?, offset?, volume?}";
            Map<String, Object> x = U.map(o);
            for (String k : x.keySet()) if (!List.of("audio", "when", "every", "offset", "volume").contains(k)) return "a sound has audio, when, every, offset and volume";
            if (!Store.AUDIO.containsKey(U.str(x, "audio"))) return "no sound '" + U.str(x, "audio") + "' in Catalog → Audios";
            if (!List.of("start", "each", "end").contains(U.str(x, "when"))) return "a sound's when is start, each (each time it repeats) or end";
            for (String k : List.of("every", "offset", "volume")) if (x.get(k) != null && !(x.get(k) instanceof Number)) return k + " must be a number";
            if (x.get("every") != null && (U.num(x, "every") < 1 || U.num(x, "every") > 20 || U.num(x, "every") != Math.floor(U.num(x, "every")))) return "every is a whole number 1–20";
            if (!Ranges.inRange(x.get("offset"), -5, 30) || !Ranges.inRange(x.get("volume"), 0, 300)) return "a sound's offset is -5–30 s, its volume 0–300 %";
        }
        return null;
    }
    private static String moveError(Map<String, Object> x, boolean custom) {
        for (String k : x.keySet()) if (!List.of("on", "speed", "amount", "part", "note", "name", "kind", "when", "movement", "steps", "sfx", "once", "element", "from", "to", "after").contains(k)) return "unknown setting '" + k + "'";
        // (2026-12-01) a scene's moving element (its parts are named e1-wing-l…), and the scene timeline: from (s), to (s;
        // none = until the end) or after another timeline entry (its number, from 0)
        if (x.get("element") != null && !U.str(x, "element").matches("e[0-9]{1,2}")) return "element is one of the scene's elements (e1, e2…)";
        if (!custom && (x.get("element") != null || x.get("from") != null || x.get("to") != null || x.get("after") != null)) return "element, from, to and after are for a picture's own moves";
        for (String k : List.of("from", "to")) if (x.get(k) != null && (!(x.get(k) instanceof Number) || U.num(x, k) < 0 || U.num(x, k) > 600)) return k + " is a number of seconds, 0–600";
        if (x.get("to") != null && x.get("from") == null) return "to needs a from";
        if (x.get("to") != null && U.num(x, "to") <= U.num(x, "from")) return "to comes after from";
        if (x.get("after") != null && (!(x.get("after") instanceof Number) || U.num(x, "after") < 0 || U.num(x, "after") > 59 || U.num(x, "after") != Math.floor(U.num(x, "after")))) return "after is the number of another timeline entry (0–59)";
        if (x.get("once") != null && !(x.get("once") instanceof Boolean)) return "once is true or false";
        String badSfx = moveSfxError(x.get("sfx"));
        if (badSfx != null) return badSfx;
        if (x.get("on") != null && !(x.get("on") instanceof Boolean)) return "on is true or false";
        String badSA = Movements.speedAmountError(x, " (1 = as built)");
        if (badSA != null) return badSA;
        if (x.get("part") != null && !U.str(x, "part").matches(Movements.PART_RE)) return "part is one of the drawing's parts";
        if (U.str(x, "note").length() > 300) return "a note is at most 300 characters";
        if (custom && x.get("when") != null && !Movements.WHEN.contains(U.str(x, "when"))) return "when is always, talking or still";
        return null;
    }

    /** The owner's tabs of Catalog → Images, Audios or Videos (beside "All …"): [{id, name, tags?, any?, q?, kind?}], each
     *  a filter on top of all of them. Kept in user-data/media/image-tabs.json, audio-tabs.json and video-tabs.json. */
    public static final Map<String, String> TAB_FILES = Map.of("images", "image-tabs.json", "audio", "audio-tabs.json", "videos", "video-tabs.json");
    static final Map<String, List<String>> TAB_KINDS = Map.of("images", List.of("picture", "svg", "lottie"), "audio", List.of("music", "effect", "voice"), "videos", List.of());
}
