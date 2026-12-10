package pixelstudios.templates;

import pixelstudios.catalog.SoundMoments;
import pixelstudios.util.Ranges;
import pixelstudios.catalog.Cards;
import pixelstudios.catalog.Story;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.Poses;
import pixelstudios.templates.Facing;
import pixelstudios.util.U;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Names, and what a template needs. */
public final class TemplateNeeds {
    // ------------------------------------------------------------ names → ids (scripts may name them)
    /** A template's id from its id or name (any case), or null. */
    public static String resolve(Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).strip();
        if (s.isEmpty()) return null;
        if (Templates.rawTemplate(s) != null) return s;
        for (Object o : Templates.allTemplates()) if (U.str(U.map(o), "name").equalsIgnoreCase(s)) return U.str(U.map(o), "id");
        return null;
    }

    /** A block's id of that kind from its id or name, or null. */
    public static String resolveBlock(String kind, Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).strip();
        Map<String, Object> b = Templates.block(s);
        if (b != null) return U.str(b, "kind").equals(kind) ? s : null;
        for (Object o : Templates.allBlocks()) { Map<String, Object> x = U.map(o); if (U.str(x, "kind").equals(kind) && U.str(x, "name").equalsIgnoreCase(s)) return U.str(x, "id"); }
        return null;
    }

    // ------------------------------------------------------------ what a template needs
    /** {characters: n, place: required | optional | none, text: required | optional | none}, from its blocks. */
    static Map<String, Object> needs(Map<String, Object> t) {
        Map<String, Object> slots = U.map(t.get("slots"));
        Map<String, Object> layout = Templates.block(U.str(slots, "layout")), bg = Templates.block(U.str(slots, "background")), text = Templates.block(U.str(slots, "big_text"));
        Map<String, Object> ln = U.map(layout == null ? null : layout.get("needs")), bn = U.map(bg == null ? null : bg.get("needs"));
        boolean textOnly = U.truthy(ln, "text");
        boolean bgPlace = bn.containsKey("place") ? U.truthy(bn, "place") : true;
        String place = !bgPlace ? "none" : textOnly ? "optional" : "required";
        String txt = text != null && "none".equals(U.str(text, "motion")) ? "none" : textOnly ? "required" : "optional";
        Map<String, Object> out = U.obj("characters", (long) U.num(ln, "characters"), "place", place, "text", txt);
        if (t.get("cast") instanceof Map<?, ?> cm && U.map(cm).get("characters") instanceof List<?> cl) out.put("characters", (long) cl.size());   // its cast's characters
        Map<String, Object> own = U.map(t.get("needs_own"));   // what the owner set (the template page's What it needs)
        if (own.get("characters") instanceof Number n) out.put("characters", n.longValue());
        for (String k : List.of("place", "text")) if (List.of("required", "optional", "none").contains(U.str(own, k))) out.put(k, U.str(own, k));
        return out;
    }

    /** A template's cast: {characters?: [{x?: -150–250 %, lift?: -30–60 %, size?: 5–150 %, flip?, delay?: 0–30 s, block?: a
     *  Characters block, …}] (0 to MAX_CHARS; its count is how many characters it shows), things?: {size?: 25–300 %, max?,
     *  count?, items?}} (ranges in PLACE_X, LIFT, DOWN, CHAR_SIZE, THING_SIZE). */
    public static String castError(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "cast must be {characters, things}";
        Map<String, Object> c = U.map(v);
        for (String k : c.keySet()) if (!List.of("characters", "things", "layers").contains(k)) return "cast: unknown part '" + k + "'";
        if (c.get("layers") != null) {   // (2026-12-02) the big text's and captions' place in the Layers' order
            if (!(c.get("layers") instanceof Map)) return "cast.layers is {text?, captions?, watermark?}";
            for (var e : U.map(c.get("layers")).entrySet()) {
                if (!TemplateLayerChecks.TEXT_LAYERS.contains(e.getKey()) && !e.getKey().equals("watermark")) return "cast.layers: only text and captions, and watermark";
                String bad = e.getKey().equals("watermark") ? TemplateLayerChecks.watermarkLayerError(e.getValue()) : TemplateLayerChecks.textLayerError(e.getKey(), e.getValue());
                if (bad != null) return "cast." + bad;
            }
        }
        if (c.get("characters") != null) {
            if (!(c.get("characters") instanceof List) || U.list(c.get("characters")).size() > Cards.MAX_CHARS) return "cast.characters is a list of 0 to " + Cards.MAX_CHARS;
            for (Object o : U.list(c.get("characters"))) {
                Map<String, Object> x = U.map(o);
                if (x.containsKey("flip")) return "a character's flip is replaced by faces (2026-12-03): \"left\", \"right\" or \"as drawn\", which way it looks on screen, whatever its place in the cast (nothing is turned by itself any more)";
                for (String k : x.keySet()) if (!List.of("x", "lift", "size", "faces", "talks", "delay", "block", "settings", "moves", "enter", "exit", "path", "rotate", "opacity", "z", "actions", "overlap_ok", "hide", "pose").contains(k)) return "a character has x, lift, size, faces, talks, delay, block, settings, moves, hide, actions, overlap_ok, enter, exit, path, rotate, opacity and z";
                String badLook = placeError(x, true, "lift");
                if (badLook != null) return "a character's " + badLook;
                String badMotion = motionError(x);
                if (badMotion != null) return badMotion;
                if (x.get("settings") != null && !(x.get("settings") instanceof Map)) return "a character's settings are {setting: value} for its Characters block";
                if (x.get("settings") != null) { String bad = TemplateLayerChecks.kindValuesError("character", U.map(x.get("settings"))); if (bad != null) return "a character's " + bad; }
                if (x.get("moves") != null) {
                    if (!(x.get("moves") instanceof List) || U.list(x.get("moves")).size() > 6) return "a character's moves are a list of at most 6 movement ids";
                    for (Object m : U.list(x.get("moves"))) { Map<String, Object> mv = Movements.get(String.valueOf(m)); if (mv == null || U.truthy(mv, "action")) return "no movement '" + m + "' (made of steps) in Catalog → Templates → Movements"; }
                }
                if (x.get("pose") != null) { String badP = Poses.pickError(x.get("pose"), null); if (badP != null) return "a character's " + badP; }   // (2026-12-09) held angles from Catalog → Templates → Poses
                if (!Ranges.inRange(x.get("delay"), 0, 30)) return "a character's delay is 0–30 s";
                String badFaces = Facing.error(x.get("faces"));
                if (badFaces != null) return "a character's " + badFaces;
                if (x.get("talks") != null && !(x.get("talks") instanceof Boolean)) return "a character's talks is true or false (its mouth moves with the words)";
                if (U.truthy(x, "block")) { Map<String, Object> b = Templates.block(U.str(x, "block")); if (b == null || !U.str(b, "kind").equals("character")) return "a character's block is a Characters block"; }
            }
        }
        if (c.get("things") != null) {
            Map<String, Object> t = U.map(c.get("things"));
            for (String k : t.keySet()) if (!List.of("size", "max", "items", "count").contains(k)) return "cast.things has size, max, count and items";
            if (!Ranges.inRange(t.get("count"), 0, Cards.MAX_THINGS)) return "cast.things.count is 0 to " + Cards.MAX_THINGS;
            if (!Ranges.inRange(t.get("size"), 25, 300) || !Ranges.inRange(t.get("max"), 0, Cards.MAX_THINGS)) return "things' size is 25–300 (%), max 0–" + Cards.MAX_THINGS;
            if (t.get("items") != null) {   // each thing on its own: where, how big, how it moves, when it comes in
                if (!(t.get("items") instanceof List) || U.list(t.get("items")).size() > Cards.MAX_THINGS) return "cast.things.items is a list of at most " + Cards.MAX_THINGS;
                for (Object o : U.list(t.get("items"))) {
                    Map<String, Object> x = U.map(o);
                    if (x.containsKey("flip")) return "a thing's flip is replaced by faces (2026-12-03): \"left\", \"right\" or \"as drawn\"";
                    String badTf = Facing.error(x.get("faces"));
                    if (badTf != null) return "a thing's " + badTf;
                    for (String k : x.keySet()) if (!List.of("x", "y", "size", "move", "delay", "enter", "exit", "path", "faces", "rotate", "opacity", "z", "settings", "actions", "overlap_ok", "hide").contains(k)) return "a thing has x, y, size, move, delay, actions, overlap_ok, hide, enter, exit, path, faces, rotate, opacity, z and settings";
                    String badLook = placeError(x, false, "y");
                    if (badLook != null) return "a thing's " + badLook;
                    if (x.get("settings") != null) {   // its own Things-block settings: how it comes in, how much it moves, its backing, how it plays
                        if (!(x.get("settings") instanceof Map)) return "a thing's settings are {enter, amount, backing, backing_colour, plays}";
                        for (String sk : U.map(x.get("settings")).keySet()) if (!List.of("enter", "amount", "backing", "backing_colour", "plays").contains(sk)) return "a thing's own settings are enter, amount, backing, backing_colour and plays";
                        String bad = TemplateLayerChecks.kindValuesError("things", U.map(x.get("settings")));   // code review 2026-12-02 #2: values too (a colour is #rrggbb)
                        if (bad != null) return "a thing's " + bad;
                    }
                    String badMotion = motionError(x);
                    if (badMotion != null) return badMotion;
                    if (!Ranges.inRange(x.get("delay"), 0, 30)) return "a thing's delay is 0–30 s";
                    if (x.get("move") != null && !List.of("still", "float", "sway", "wiggle", "breathe", "spin", "tilt", "pulse").contains(U.str(x, "move"))) return "a thing's move is still, float, sway, wiggle, breathe, spin, tilt or pulse";
                }
            }
        }
        return null;
    }
    public static final int MAX_ACTIONS = 6;
    static final List<String> ENTERS = List.of("block", "none", "fade", "pop", "zoom", "from-left", "from-right", "from-top", "from-bottom", "spin", "bounce", "flip", "blur", "swing", "grow", "wipe");
    static final List<String> EXITS = List.of("none", "fade", "shrink", "to-left", "to-right", "to-top", "to-bottom", "spin", "flip", "blur", "fall", "pop-out", "wipe");
    static final List<String> EASES = List.of("linear", "springy", "gentle", "snappy");
    /** Where a character or thing ends up (a template's cast member, or a scene's layer), one set of ranges for both:
     *  x across -150–250 % (2026-12-01: wide enough for a big picture to start and end fully off screen); y a character's
     *  raised -30–60 % (its lift), a thing's down -150–250 %; size a character's
     *  height 5–150 %, a thing's width 2–150 %; rotate -180–180°; opacity 5–100 %; z 0–99 (front is higher). */
    static final double[] PLACE_X = {-150, 250}, LIFT = {-30, 60}, DOWN = {-150, 250}, CHAR_SIZE = {5, 150}, THING_SIZE = {2, 150};
    /** A path's points, in % of the frame (2026-12-01: off screen too, so a chariot as wide as the frame comes in from fully outside). */
    static final double[] PATH_XY = {-150, 250};
    static String placeError(Map<String, Object> x, boolean character, String yKey) {
        for (String k : List.of("x", yKey, "size", "rotate", "opacity", "z")) if (x.get(k) != null && !(x.get(k) instanceof Number)) return k + " must be a number";
        double[] y = character ? LIFT : DOWN, size = character ? CHAR_SIZE : THING_SIZE;
        if (!Ranges.inRange(x.get("x"), PLACE_X[0], PLACE_X[1]) || !Ranges.inRange(x.get(yKey), y[0], y[1]) || !Ranges.inRange(x.get("size"), size[0], size[1]))
            return "x is " + (long) PLACE_X[0] + "–" + (long) PLACE_X[1] + " %, " + yKey + " " + (long) y[0] + "–" + (long) y[1] + " %, size " + (long) size[0] + "–" + (long) size[1] + " %";
        return Ranges.inRange(x.get("rotate"), -180, 180) && Ranges.inRange(x.get("opacity"), 5, 100) && Ranges.inRange(x.get("z"), 0, 99) ? null : "rotate is -180–180, opacity 5–100, z 0–99";
    }
    /** How a cast member comes in (enter: {style, duration?}), goes out (exit: {style, at?: seconds before the end,
     *  duration?}) and moves across the frame (path: {points: [{x, y}] 2–8, duration, mode: once | loop | pingpong, start?});
     *  each may carry moves: [movement ids] done only during it. */
    static String motionError(Map<String, Object> x) {
        if (x.get("overlap_ok") != null && !(x.get("overlap_ok") instanceof Boolean)) return "overlap_ok is true or false (it may overlap others: meant)";
        if (x.get("hide") != null) {   // (2026-12-01) parts of its picture hidden in this place (a rider's legs inside a chariot)
            if (!(x.get("hide") instanceof List) || U.list(x.get("hide")).size() > 40) return "hide is a list of at most 40 of its picture's parts (leg-l, shin-r, held…)";
            for (Object o : U.list(x.get("hide"))) if (!String.valueOf(o).matches(Movements.PART_RE)) return "hide names its picture's parts (leg-l, shin-r, held…), not '" + o + "'";
        }
        if (x.get("enter") != null) {
            Map<String, Object> e = U.map(x.get("enter"));
            if (!(x.get("enter") instanceof Map) || !ENTERS.contains(U.str(e, "style")) || !Ranges.inRange(e.get("duration"), 0.1, 10)) return "enter is {style: " + String.join(" | ", ENTERS) + ", duration?: 0.1–10 s}";
        }
        if (x.get("exit") != null) {
            Map<String, Object> e = U.map(x.get("exit"));
            if (!(x.get("exit") instanceof Map) || !EXITS.contains(U.str(e, "style")) || !Ranges.inRange(e.get("duration"), 0.1, 10) || !Ranges.inRange(e.get("at"), 0, 60)) return "exit is {style: " + String.join(" | ", EXITS) + ", at?: seconds before the end, duration?}";
        }
        if (x.get("path") != null) {
            Map<String, Object> p = U.map(x.get("path"));
            if (!(x.get("path") instanceof Map)) return "path is {points, duration, mode}";
            List<Object> pts = U.list(p.get("points"));
            if (pts.size() < 2 || pts.size() > 8) return "a path has 2 to 8 points";
            for (Object o : pts) { Map<String, Object> q = U.map(o); if (!(q.get("x") instanceof Number) || !(q.get("y") instanceof Number) || !Ranges.inRange(q.get("x"), PATH_XY[0], PATH_XY[1]) || !Ranges.inRange(q.get("y"), PATH_XY[0], PATH_XY[1])) return "a path's points are {x, y} in % of the frame, each " + (long) PATH_XY[0] + "–" + (long) PATH_XY[1] + " (off screen is fine)"; }
            if (!(p.get("duration") instanceof Number) || !Ranges.inRange(p.get("duration"), 0.5, 60)) return "a path's duration is 0.5–60 s";
            if (p.get("mode") != null && !List.of("once", "loop", "pingpong").contains(U.str(p, "mode"))) return "a path's mode is once, loop or pingpong";
            if (!Ranges.inRange(p.get("start"), 0, 60)) return "a path's start is 0–60 s";
        }
        if (x.get("actions") != null) {   // movements played once at a moment of the scene (2026-12-01): [{move, when, offset?}]
            if (!(x.get("actions") instanceof List) || U.list(x.get("actions")).size() > MAX_ACTIONS) return "actions is a list of at most " + MAX_ACTIONS + " {move, when, offset?}";
            for (Object o : U.list(x.get("actions"))) {
                if (!(o instanceof Map)) return "each action is {move, when, offset?}";
                Map<String, Object> a = U.map(o);
                for (String k : a.keySet()) if (!List.of("move", "when", "offset").contains(k)) return "an action has move, when and offset";
                Map<String, Object> mv = Movements.get(U.str(a, "move"));
                if (mv == null || U.truthy(mv, "action")) return "an action's move is a movement (made of steps) from Catalog → Templates → Movements, not '" + U.str(a, "move") + "'";
                if (!SoundMoments.SFX_WHEN.matcher(U.str(a, "when")).matches() && !U.str(a, "when").matches("prev:(start|end)")) return "an action's when is a moment like a sound's (start, end, text, word:<n>, in:characters.<n>, action:characters.<n>.<k>, actionend:characters.<n>.<k>…) or prev:start|prev:end (its previous action's)";
                if (a.get("offset") != null && (!(a.get("offset") instanceof Number) || !Ranges.inRange(a.get("offset"), -5, 30))) return "an action's offset is -5–30 s";
            }
        }
        for (String ph : List.of("enter", "exit", "path")) {   // movements done only while it comes in, goes out or moves across
            if (!(x.get(ph) instanceof Map)) continue;
            Map<String, Object> pm = U.map(x.get(ph));
            if (pm.get("ease") != null && !EASES.contains(U.str(pm, "ease"))) return ph + ".ease is linear, springy, gentle or snappy";
            if (pm.get("face") != null && !(pm.get("face") instanceof Boolean)) return ph + ".face is true or false";
            Object ms = U.map(x.get(ph)).get("moves");
            if (ms == null) continue;
            if (!(ms instanceof List) || U.list(ms).size() > 4) return ph + ".moves is a list of up to 4 movement ids";
            for (Object m : U.list(ms)) { Map<String, Object> mv = Movements.get(String.valueOf(m)); if (mv == null || U.truthy(mv, "action")) return "no movement '" + m + "' (made of steps) in Catalog → Templates → Movements"; }
        }
        return null;
    }

    /** needs_own: {characters?: 0–3, place?, text?: required | optional | none}; null when fine. */
    public static String needsOwnError(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "needs_own must be {characters, place, text}";
        Map<String, Object> m = U.map(v);
        for (String k : m.keySet()) if (!List.of("characters", "place", "text").contains(k)) return "needs_own: unknown part '" + k + "'";
        if (m.get("characters") != null && (!(m.get("characters") instanceof Number n) || n.doubleValue() < 0 || n.doubleValue() > Cards.MAX_CHARS || n.doubleValue() != Math.floor(n.doubleValue()))) return "needs_own.characters is 0 to " + Cards.MAX_CHARS;
        for (String k : List.of("place", "text")) if (m.get(k) != null && !List.of("required", "optional", "none").contains(U.str(m, k))) return "needs_own." + k + " is required, optional or none";
        return null;
    }

    /** What's missing for a scene to be made with its template ("needs 2 characters, has 1"…); empty when it's fine. */
    static List<Object> check(Map<String, Object> reel, Map<String, Object> clip, String templateId) {
        List<Object> out = new ArrayList<>();
        if (templateId == null || templateId.isEmpty()) return out;
        Map<String, Object> t = Templates.rawTemplate(templateId);
        if (t == null) { out.add("its template isn't there any more"); return out; }
        Map<String, Object> n = needs(TemplateMembers.forScene(t, clip));
        int chars = 0, places = 0;
        List<String> noPic = new ArrayList<>();
        Map<String, Object> pics = U.map(clip.get("images"));   // the scene's own pictures take the place of the story's
        boolean ownChars = !U.list(pics.get("characters")).isEmpty(), ownPlace = U.truthy(pics, "place") || U.truthy(U.map(clip.get("bg")), "same");   // the scene before's background counts
        for (Object o : U.list(clip.get("image_refs"))) {
            Map<String, Object> x = Story.item(reel, String.valueOf(o));
            if (x == null) continue;
            String kind = U.str(x, "kind");
            if ((kind.equals("character") && ownChars) || (kind.equals("place") && ownPlace)) continue;
            if (kind.equals("character")) chars++;
            if (kind.equals("place")) places++;
            if (!U.truthy(x, "image") && !kind.equals("thing")) noPic.add(U.str(x, "name"));
        }
        chars += U.list(pics.get("characters")).size();
        if (ownPlace) places++;
        List<Object> own = new ArrayList<>(U.list(pics.get("characters")));   // its own cards that have no picture yet
        if (ownPlace) own.add(U.str(pics, "place"));
        for (Object o : own) {
            Map<String, Object> x = Story.item(reel, String.valueOf(o));
            if (x != null && !U.truthy(x, "image") && !noPic.contains(U.str(x, "name"))) noPic.add(U.str(x, "name"));
        }
        long need = (long) U.num(n, "characters");
        if (chars < need) out.add("needs " + need + " character" + (need == 1 ? "" : "s") + ", has " + chars);
        else if (chars > need) out.add(need == 0 ? "shows no characters (" + chars + " ticked)" : "shows only " + need + " character" + (need == 1 ? "" : "s") + " (" + chars + " ticked)");
        if (U.str(n, "place").equals("required") && places == 0) out.add("needs a place");
        if (U.str(n, "text").equals("required") && U.str(clip, "on_screen_text").isBlank()) out.add("needs on-screen text");
        for (String nm : noPic) out.add(nm + " has no picture yet");
        return out;
    }

    /** The template with a scene's own blocks in place of some of its slots. */
    static Map<String, Object> withOverrides(Map<String, Object> t, Map<String, Object> overrides) {
        if (overrides.isEmpty()) return t;
        Map<String, Object> o = new LinkedHashMap<>(t), slots = new LinkedHashMap<>(U.map(t.get("slots")));
        slots.putAll(overrides);
        o.put("slots", slots);
        return o;
    }
}
