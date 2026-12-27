package pixelstudios.templates;

import pixelstudios.templates.api.TemplateKeys;
import pixelstudios.util.Keys;
import pixelstudios.catalog.SoundMoments;
import pixelstudios.util.Ranges;
import pixelstudios.catalog.Cards;
import pixelstudios.catalog.Story;
import pixelstudios.catalog.Movements;
import pixelstudios.catalog.Poses;
import pixelstudios.templates.Facing;
import pixelstudios.util.Util;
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
        for (Object o : Templates.allTemplates()) if (Util.str(Util.map(o), Keys.NAME).equalsIgnoreCase(s)) return Util.str(Util.map(o), Keys.ID);
        return null;
    }

    /** A block's id of that kind from its id or name, or null. */
    public static String resolveBlock(String kind, Object v) {
        if (v == null) return null;
        String s = String.valueOf(v).strip();
        Map<String, Object> b = Templates.block(s);
        if (b != null) return Util.str(b, Keys.KIND).equals(kind) ? s : null;
        for (Object o : Templates.allBlocks()) { Map<String, Object> x = Util.map(o); if (Util.str(x, Keys.KIND).equals(kind) && Util.str(x, Keys.NAME).equalsIgnoreCase(s)) return Util.str(x, Keys.ID); }
        return null;
    }

    // ------------------------------------------------------------ what a template needs
    /** {characters: n, place: required | optional | none, text: required | optional | none}, from its blocks. */
    static Map<String, Object> needs(Map<String, Object> t) {
        Map<String, Object> slots = Util.map(t.get(Keys.SLOTS));
        Map<String, Object> layout = Templates.block(Util.str(slots, Keys.LAYOUT)), bg = Templates.block(Util.str(slots, Keys.BACKGROUND)), text = Templates.block(Util.str(slots, TemplateKeys.BIG_TEXT));
        Map<String, Object> ln = Util.map(layout == null ? null : layout.get(Keys.NEEDS)), bn = Util.map(bg == null ? null : bg.get(Keys.NEEDS));
        boolean textOnly = Util.truthy(ln, Keys.TEXT);
        boolean bgPlace = bn.containsKey(Keys.PLACE) ? Util.truthy(bn, Keys.PLACE) : true;
        String place = !bgPlace ? "none" : textOnly ? "optional" : "required";
        String txt = text != null && "none".equals(Util.str(text, Keys.MOTION)) ? "none" : textOnly ? "required" : "optional";
        Map<String, Object> out = Util.obj(Keys.CHARACTERS, (long) Util.num(ln, Keys.CHARACTERS), Keys.PLACE, place, Keys.TEXT, txt);
        if (t.get(Keys.CAST) instanceof Map<?, ?> cm && Util.map(cm).get(Keys.CHARACTERS) instanceof List<?> cl) out.put(Keys.CHARACTERS, (long) cl.size());   // its cast's characters
        Map<String, Object> own = Util.map(t.get(TemplateKeys.NEEDS_OWN));   // what the owner set (the template page's What it needs)
        if (own.get(Keys.CHARACTERS) instanceof Number n) out.put(Keys.CHARACTERS, n.longValue());
        for (String k : List.of("place", "text")) if (List.of("required", "optional", "none").contains(Util.str(own, k))) out.put(k, Util.str(own, k));
        return out;
    }

    /** A template's cast: {characters?: [{x?: -150–250 %, lift?: -30–60 %, size?: 5–150 %, flip?, delay?: 0–30 s, block?: a
     *  Characters block, …}] (0 to MAX_CHARS; its count is how many characters it shows), things?: {size?: 25–300 %, max?,
     *  count?, items?}} (ranges in PLACE_X, LIFT, DOWN, CHAR_SIZE, THING_SIZE). */
    public static String castError(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "cast must be {characters, things}";
        Map<String, Object> c = Util.map(v);
        for (String k : c.keySet()) if (!List.of("characters", "things", "layers").contains(k)) return "cast: unknown part '" + k + "'";
        if (c.get(Keys.LAYERS) != null) {   // (2026-12-02) the big text's and captions' place in the Layers' order
            if (!(c.get(Keys.LAYERS) instanceof Map)) return "cast.layers is {text?, captions?, watermark?}";
            for (var e : Util.map(c.get(Keys.LAYERS)).entrySet()) {
                if (!TemplateLayerChecks.TEXT_LAYERS.contains(e.getKey()) && !e.getKey().equals("watermark")) return "cast.layers: only text and captions, and watermark";
                String bad = e.getKey().equals("watermark") ? TemplateLayerChecks.watermarkLayerError(e.getValue()) : TemplateLayerChecks.textLayerError(e.getKey(), e.getValue());
                if (bad != null) return "cast." + bad;
            }
        }
        if (c.get(Keys.CHARACTERS) != null) {
            if (!(c.get(Keys.CHARACTERS) instanceof List) || Util.list(c.get(Keys.CHARACTERS)).size() > Cards.MAX_CHARS) return "cast.characters is a list of 0 to " + Cards.MAX_CHARS;
            for (Object o : Util.list(c.get(Keys.CHARACTERS))) {
                Map<String, Object> x = Util.map(o);
                if (x.containsKey(Keys.FLIP)) return "a character's flip is replaced by faces (2026-12-03): \"left\", \"right\" or \"as drawn\", which way it looks on screen, whatever its place in the cast (nothing is turned by itself any more)";
                for (String k : x.keySet()) if (!List.of("x", "lift", "size", "faces", "talks", "lipsync", "delay", "block", "settings", "moves", "enter", "exit", "path", "turn", "tilt", "rotate", "opacity", "z", "actions", "overlap_ok", "hide", "pose", MemberMoments.PART_TIMES).contains(k)) return "a character has x, lift, size, faces, talks, lipsync, delay, block, settings, moves, hide, part_times, pose, actions, overlap_ok, enter, exit, path, turn, tilt, rotate, opacity and z";
                String badLook = placeError(x, true, "lift");
                if (badLook != null) return "a character's " + badLook;
                String badMotion = motionError(x);
                if (badMotion != null) return badMotion;
                if (x.get(Keys.SETTINGS) != null && !(x.get(Keys.SETTINGS) instanceof Map)) return "a character's settings are {setting: value} for its Characters block";
                if (x.get(Keys.SETTINGS) != null) { String bad = TemplateLayerChecks.kindValuesError("character", Util.map(x.get(Keys.SETTINGS))); if (bad != null) return "a character's " + bad; }
                if (x.get(Keys.MOVES) != null) {
                    if (!(x.get(Keys.MOVES) instanceof List) || Util.list(x.get(Keys.MOVES)).size() > 6) return "a character's moves are a list of at most 6 movement ids";
                    for (Object m : Util.list(x.get(Keys.MOVES))) { Map<String, Object> mv = Movements.get(String.valueOf(m)); if (mv == null || Util.truthy(mv, Keys.ACTION)) return "no movement '" + m + "' (made of steps) in Catalog → Templates → Movements"; }
                }
                if (x.get(Keys.POSE) != null) { String badP = Poses.pickError(x.get(Keys.POSE), null); if (badP != null) return "a character's " + badP; }   // (2026-12-09) held angles from Catalog → Templates → Poses
                if (!Ranges.inRange(x.get(Keys.DELAY), 0, 30)) return "a character's delay is 0–30 s";
                String badFaces = Facing.error(x.get(TemplateKeys.FACES));
                if (badFaces != null) return "a character's " + badFaces;
                if (x.get(Keys.TALKS) != null && !(x.get(Keys.TALKS) instanceof Boolean)) return "a character's talks is true or false (its mouth moves with the words)";
                if (x.get(Keys.LIPSYNC) != null && !(x.get(Keys.LIPSYNC) instanceof Boolean)) return "a character's lipsync is true or false (left out or true: its mouth takes the shape of each sound; false: it only opens and closes)";
                if (Util.truthy(x, Keys.BLOCK)) { Map<String, Object> b = Templates.block(Util.str(x, Keys.BLOCK)); if (b == null || !Util.str(b, Keys.KIND).equals("character")) return "a character's block is a Characters block"; }
            }
        }
        if (c.get(Keys.THINGS) != null) {
            Map<String, Object> t = Util.map(c.get(Keys.THINGS));
            for (String k : t.keySet()) if (!List.of("size", "max", "items", "count").contains(k)) return "cast.things has size, max, count and items";
            if (!Ranges.inRange(t.get(Keys.COUNT), 0, Cards.MAX_THINGS)) return "cast.things.count is 0 to " + Cards.MAX_THINGS;
            if (!Ranges.inRange(t.get(Keys.SIZE), 25, 300) || !Ranges.inRange(t.get(Keys.MAX), 0, Cards.MAX_THINGS)) return "things' size is 25–300 (%), max 0–" + Cards.MAX_THINGS;
            if (t.get(Keys.ITEMS) != null) {   // each thing on its own: where, how big, how it moves, when it comes in
                if (!(t.get(Keys.ITEMS) instanceof List) || Util.list(t.get(Keys.ITEMS)).size() > Cards.MAX_THINGS) return "cast.things.items is a list of at most " + Cards.MAX_THINGS;
                for (Object o : Util.list(t.get(Keys.ITEMS))) {
                    Map<String, Object> x = Util.map(o);
                    if (x.containsKey(Keys.FLIP)) return "a thing's flip is replaced by faces (2026-12-03): \"left\", \"right\" or \"as drawn\"";
                    String badTf = Facing.error(x.get(TemplateKeys.FACES));
                    if (badTf != null) return "a thing's " + badTf;
                    for (String k : x.keySet()) if (!List.of("x", "y", "size", "move", "delay", "enter", "exit", "path", "faces", "turn", "tilt", "rotate", "opacity", "z", "settings", "actions", "overlap_ok", "hide", MemberMoments.PART_TIMES).contains(k)) return "a thing has x, y, size, move, delay, actions, overlap_ok, hide, part_times, enter, exit, path, faces, turn, tilt, rotate, opacity, z and settings";
                    String badLook = placeError(x, false, "y");
                    if (badLook != null) return "a thing's " + badLook;
                    if (x.get(Keys.SETTINGS) != null) {   // its own Things-block settings: how it comes in, how much it moves, its backing, how it plays
                        if (!(x.get(Keys.SETTINGS) instanceof Map)) return "a thing's settings are {enter, amount, backing, backing_colour, plays}";
                        for (String sk : Util.map(x.get(Keys.SETTINGS)).keySet()) if (!List.of("enter", "amount", "backing", "backing_colour", "plays").contains(sk)) return "a thing's own settings are enter, amount, backing, backing_colour and plays";
                        String bad = TemplateLayerChecks.kindValuesError("things", Util.map(x.get(Keys.SETTINGS)));   // code review 2026-12-02 #2: values too (a colour is #rrggbb)
                        if (bad != null) return "a thing's " + bad;
                    }
                    String badMotion = motionError(x);
                    if (badMotion != null) return badMotion;
                    if (!Ranges.inRange(x.get(Keys.DELAY), 0, 30)) return "a thing's delay is 0–30 s";
                    if (x.get(Keys.MOVE) != null && !List.of("still", "float", "sway", "wiggle", "breathe", "spin", "tilt", "pulse").contains(Util.str(x, Keys.MOVE))) return "a thing's move is still, float, sway, wiggle, breathe, spin, tilt or pulse";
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
     *  height 5–150 %, a thing's width 2–150 %; rotate -180–180°; opacity 5–100 %; z 0–99 (front is higher).
     *  (2026-12-27) a 3D picture turns about two more axes: turn (horizontal) -180–180°, tilt (vertical) -90–90°; a flat one ignores them. */
    static final double[] PLACE_X = {-150, 250}, LIFT = {-30, 60}, DOWN = {-150, 250}, CHAR_SIZE = {5, 150}, THING_SIZE = {2, 150};
    /** A path's points, in % of the frame (2026-12-01: off screen too, so a chariot as wide as the frame comes in from fully outside). */
    static final double[] PATH_XY = {-150, 250};
    static String placeError(Map<String, Object> x, boolean character, String yKey) {
        for (String k : List.of("x", yKey, "size", "turn", "tilt", "rotate", "opacity", "z")) if (x.get(k) != null && !(x.get(k) instanceof Number)) return k + " must be a number";
        double[] y = character ? LIFT : DOWN, size = character ? CHAR_SIZE : THING_SIZE;
        if (!Ranges.inRange(x.get(Keys.X), PLACE_X[0], PLACE_X[1]) || !Ranges.inRange(x.get(yKey), y[0], y[1]) || !Ranges.inRange(x.get(Keys.SIZE), size[0], size[1]))
            return "x is " + (long) PLACE_X[0] + "–" + (long) PLACE_X[1] + " %, " + yKey + " " + (long) y[0] + "–" + (long) y[1] + " %, size " + (long) size[0] + "–" + (long) size[1] + " %";
        if (!Ranges.inRange(x.get(TemplateKeys.TURN), -180, 180) || !Ranges.inRange(x.get(TemplateKeys.TILT), -90, 90)) return "turn is -180–180, tilt -90–90 (degrees, for a 3D picture)";
        return Ranges.inRange(x.get(TemplateKeys.ROTATE), -180, 180) && Ranges.inRange(x.get(Keys.OPACITY), 5, 100) && Ranges.inRange(x.get(TemplateKeys.Z), 0, 99) ? null : "rotate is -180–180, opacity 5–100, z 0–99";
    }
    /** How a cast member comes in (enter: {style, duration?}), goes out (exit: {style, at?: seconds before the end,
     *  duration?}) and moves across the frame (path: {points: [{x, y}] 2–8, duration, mode: once | loop | pingpong, start?});
     *  each may carry moves: [movement ids] done only during it. */
    static String motionError(Map<String, Object> x) {
        if (x.get(Keys.OVERLAP_OK) != null && !(x.get(Keys.OVERLAP_OK) instanceof Boolean)) return "overlap_ok is true or false (it may overlap others: meant)";
        if (x.get(Keys.HIDE) != null) {   // (2026-12-01) parts of its picture hidden in this place (a rider's legs inside a chariot)
            if (!(x.get(Keys.HIDE) instanceof List) || Util.list(x.get(Keys.HIDE)).size() > 40) return "hide is a list of at most 40 of its picture's parts (leg-l, shin-r, held…)";
            for (Object o : Util.list(x.get(Keys.HIDE))) if (!String.valueOf(o).matches(Movements.PART_RE)) return "hide names its picture's parts (leg-l, shin-r, held…), not '" + o + "'";
        }
        String badMoment = MemberMoments.error(x);
        if (badMoment != null) return badMoment;
        if (x.get(TemplateKeys.ENTER) != null) {
            Map<String, Object> e = Util.map(x.get(TemplateKeys.ENTER));
            if (!(x.get(TemplateKeys.ENTER) instanceof Map) || !ENTERS.contains(Util.str(e, Keys.STYLE)) || !Ranges.inRange(e.get(Keys.DURATION), 0.1, 10)) return "enter is {style: " + String.join(" | ", ENTERS) + ", duration?: 0.1–10 s}";
        }
        if (x.get(TemplateKeys.EXIT) != null) {
            Map<String, Object> e = Util.map(x.get(TemplateKeys.EXIT));
            if (!(x.get(TemplateKeys.EXIT) instanceof Map) || !EXITS.contains(Util.str(e, Keys.STYLE)) || !Ranges.inRange(e.get(Keys.DURATION), 0.1, 10) || !Ranges.inRange(e.get(Keys.AT), 0, 60)) return "exit is {style: " + String.join(" | ", EXITS) + ", at?: seconds before the end, duration?}";
        }
        if (x.get(Keys.PATH) != null) {
            Map<String, Object> p = Util.map(x.get(Keys.PATH));
            if (!(x.get(Keys.PATH) instanceof Map)) return "path is {points, duration, mode}";
            List<Object> pts = Util.list(p.get(TemplateKeys.POINTS));
            if (pts.size() < 2 || pts.size() > 8) return "a path has 2 to 8 points";
            for (Object o : pts) { Map<String, Object> q = Util.map(o); if (!(q.get(Keys.X) instanceof Number) || !(q.get(Keys.Y) instanceof Number) || !Ranges.inRange(q.get(Keys.X), PATH_XY[0], PATH_XY[1]) || !Ranges.inRange(q.get(Keys.Y), PATH_XY[0], PATH_XY[1])) return "a path's points are {x, y} in % of the frame, each " + (long) PATH_XY[0] + "–" + (long) PATH_XY[1] + " (off screen is fine)"; }
            if (!(p.get(Keys.DURATION) instanceof Number) || !Ranges.inRange(p.get(Keys.DURATION), 0.1, 60)) return "a path's duration is 0.1–60 s";
            if (p.get(Keys.MODE) != null && !List.of("once", "loop", "pingpong").contains(Util.str(p, Keys.MODE))) return "a path's mode is once, loop or pingpong";
            if (!Ranges.inRange(p.get(Keys.START), 0, 60)) return "a path's start is 0–60 s";
        }
        if (x.get(Keys.ACTIONS) != null) {   // movements played once at a moment of the scene (2026-12-01): [{move, when, offset?}]
            if (!(x.get(Keys.ACTIONS) instanceof List) || Util.list(x.get(Keys.ACTIONS)).size() > MAX_ACTIONS) return "actions is a list of at most " + MAX_ACTIONS + " {move, when, offset?}";
            for (Object o : Util.list(x.get(Keys.ACTIONS))) {
                if (!(o instanceof Map)) return "each action is {move, when, offset?}";
                Map<String, Object> a = Util.map(o);
                for (String k : a.keySet()) if (!List.of("move", "when", "offset").contains(k)) return "an action has move, when and offset";
                Map<String, Object> mv = Movements.get(Util.str(a, Keys.MOVE));
                if (mv == null || Util.truthy(mv, Keys.ACTION)) return "an action's move is a movement (made of steps) from Catalog → Templates → Movements, not '" + Util.str(a, Keys.MOVE) + "'";
                if (!SoundMoments.SFX_WHEN.matcher(Util.str(a, Keys.WHEN)).matches() && !Util.str(a, Keys.WHEN).matches("prev:(start|end)")) return "an action's when is a moment like a sound's (start, end, text, word:<n>, in:characters.<n>, action:characters.<n>.<k>, actionend:characters.<n>.<k>…) or prev:start|prev:end (its previous action's)";
                if (a.get(Keys.OFFSET) != null && (!(a.get(Keys.OFFSET) instanceof Number) || !Ranges.inRange(a.get(Keys.OFFSET), -5, 30))) return "an action's offset is -5–30 s";
            }
        }
        for (String ph : List.of("enter", "exit", "path")) {   // movements done only while it comes in, goes out or moves across
            if (!(x.get(ph) instanceof Map)) continue;
            Map<String, Object> pm = Util.map(x.get(ph));
            if (pm.get(Keys.EASE) != null && !EASES.contains(Util.str(pm, Keys.EASE))) return ph + ".ease is linear, springy, gentle or snappy";
            if (pm.get(TemplateKeys.FACE) != null && !(pm.get(TemplateKeys.FACE) instanceof Boolean)) return ph + ".face is true or false";
            // (2026-12-12) a path as one smooth curve that it turns along: drawn by the motion effects add-on (straight stretches without it)
            if (ph.equals("path") && pm.get(TemplateKeys.CURVE) != null && !List.of("straight", "smooth").contains(Util.str(pm, TemplateKeys.CURVE))) return "path.curve is straight or smooth";
            if (ph.equals("path") && pm.get(TemplateKeys.TURN) != null && !(pm.get(TemplateKeys.TURN) instanceof Boolean)) return "path.turn is true or false";
            if (ph.equals("path") && Boolean.TRUE.equals(pm.get(TemplateKeys.TURN)) && !"smooth".equals(Util.str(pm, TemplateKeys.CURVE))) return "path.turn needs path.curve smooth (it turns along the curve)";
            Object ms = Util.map(x.get(ph)).get(Keys.MOVES);
            if (ms == null) continue;
            if (!(ms instanceof List) || Util.list(ms).size() > 4) return ph + ".moves is a list of up to 4 movement ids";
            for (Object m : Util.list(ms)) { Map<String, Object> mv = Movements.get(String.valueOf(m)); if (mv == null || Util.truthy(mv, Keys.ACTION)) return "no movement '" + m + "' (made of steps) in Catalog → Templates → Movements"; }
        }
        return null;
    }

    public static final List<String> PREVIEW_PARTS = List.of("place", "text", "narration");
    /** preview: {place?: a picture of Library → Images (a 3D scene plays), text?, narration?}; null when fine. A picture that is gone isn't an error: the sample shows. */
    public static String previewError(Object v) {
        if (!(v instanceof Map)) return "preview must be {place, text, narration}";
        for (Map.Entry<String, Object> e : Util.map(v).entrySet()) {
            if (!PREVIEW_PARTS.contains(e.getKey())) return "preview: unknown part '" + e.getKey() + "'";
            if (e.getValue() != null && !(e.getValue() instanceof String)) return "preview." + e.getKey() + " is text";
        }
        String place = Util.str(Util.map(v), "place");
        if (!place.isEmpty() && !place.matches("img-[0-9a-z]{1,40}")) return "preview.place is the id of a picture (img-…)";
        if (Util.str(Util.map(v), "text").length() > 80 || Util.str(Util.map(v), "narration").length() > 300) return "preview: text is at most 80 characters, narration at most 300";
        return null;
    }

    /** needs_own: {characters?: 0–3, place?, text?: required | optional | none}; null when fine. */
    public static String needsOwnError(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "needs_own must be {characters, place, text}";
        Map<String, Object> m = Util.map(v);
        for (String k : m.keySet()) if (!List.of("characters", "place", "text").contains(k)) return "needs_own: unknown part '" + k + "'";
        if (m.get(Keys.CHARACTERS) != null && (!(m.get(Keys.CHARACTERS) instanceof Number n) || n.doubleValue() < 0 || n.doubleValue() > Cards.MAX_CHARS || n.doubleValue() != Math.floor(n.doubleValue()))) return "needs_own.characters is 0 to " + Cards.MAX_CHARS;
        for (String k : List.of("place", "text")) if (m.get(k) != null && !List.of("required", "optional", "none").contains(Util.str(m, k))) return "needs_own." + k + " is required, optional or none";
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
        Map<String, Object> pics = Util.map(clip.get(Keys.IMAGES));   // the scene's own pictures take the place of the story's
        boolean ownChars = !Util.list(pics.get(Keys.CHARACTERS)).isEmpty(), ownPlace = Util.truthy(pics, Keys.PLACE) || Util.truthy(Util.map(clip.get(Keys.BG)), Keys.SAME);   // the scene before's background counts
        for (Object o : Util.list(clip.get(Keys.IMAGE_REFS))) {
            Map<String, Object> x = Story.item(reel, String.valueOf(o));
            if (x == null) continue;
            String kind = Util.str(x, Keys.KIND);
            if ((kind.equals("character") && ownChars) || (kind.equals("place") && ownPlace)) continue;
            if (kind.equals("character")) chars++;
            if (kind.equals("place")) places++;
            if (!Util.truthy(x, Keys.IMAGE) && !kind.equals("thing")) noPic.add(Util.str(x, Keys.NAME));
        }
        chars += Util.list(pics.get(Keys.CHARACTERS)).size();
        if (ownPlace) places++;
        List<Object> own = new ArrayList<>(Util.list(pics.get(Keys.CHARACTERS)));   // its own cards that have no picture yet
        if (ownPlace) own.add(Util.str(pics, Keys.PLACE));
        for (Object o : own) {
            Map<String, Object> x = Story.item(reel, String.valueOf(o));
            if (x != null && !Util.truthy(x, Keys.IMAGE) && !noPic.contains(Util.str(x, Keys.NAME))) noPic.add(Util.str(x, Keys.NAME));
        }
        long need = (long) Util.num(n, Keys.CHARACTERS);
        if (chars < need) out.add("needs " + need + " character" + (need == 1 ? "" : "s") + ", has " + chars);
        else if (chars > need) out.add(need == 0 ? "shows no characters (" + chars + " ticked)" : "shows only " + need + " character" + (need == 1 ? "" : "s") + " (" + chars + " ticked)");
        if (Util.str(n, Keys.PLACE).equals("required") && places == 0) out.add("needs a place");
        if (Util.str(n, Keys.TEXT).equals("required") && Util.str(clip, Keys.ON_SCREEN_TEXT).isBlank()) out.add("needs on-screen text");
        for (String nm : noPic) out.add(nm + " has no picture yet");
        return out;
    }

    /** The template with a scene's own blocks in place of some of its slots. */
    static Map<String, Object> withOverrides(Map<String, Object> t, Map<String, Object> overrides) {
        if (overrides.isEmpty()) return t;
        Map<String, Object> o = new LinkedHashMap<>(t), slots = new LinkedHashMap<>(Util.map(t.get(Keys.SLOTS)));
        slots.putAll(overrides);
        o.put(Keys.SLOTS, slots);
        return o;
    }
}
