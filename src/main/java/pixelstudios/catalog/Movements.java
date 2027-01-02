package pixelstudios.catalog;

import pixelstudios.util.Log;
import java.util.Collections;
import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.addons.AddOnData;
import pixelstudios.util.Ranges;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreLoader;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Catalog → Templates → Movements (2026-11-30): one shared set of movements a rigged picture can do. A movement has a
 * name, a description and tags, and either an action the studio draws itself (talk, blink, nod, wave, walk, idle) or
 * steps: one or more of the drawing's named parts, each with one move (swing, nod, bob, pulse, spin, blink, glow, shake;
 * several steps can share a part, so a part can swing and pulse at once). A picture's Movements tab (image.moves) only
 * picks movements from here, each with its own speed, amount, when and note.
 *
 * <p>Built-in ones ship with the app; the owner's are user-data/catalog/movements/&lt;id&gt;.json. GET /movements;
 * POST /movements {id?, from?, name, description?, tags?, steps?, when?}; DELETE /movements/&lt;id&gt; (into Recently deleted).
 */
public final class Movements {
    private Movements() {}

    static final List<String> ACTIONS = List.of("talk", "blink", "nod", "wave", "walk", "idle");
    /** What a movement (or a movable aspect) is for (2026-12-03, owner): drawn pictures with named parts, or 3D models. A
     *  picture is offered, and takes, only those of its own type; the built-in actions are done each type's own way. */
    public static final List<String> TYPES = List.of("rigged-2d", "3d");
    public static String typeOf(Map<String, Object> m) { return Util.truthy(m, Keys.TYPE) ? Util.str(m, Keys.TYPE) : "rigged-2d"; }
    /** A picture's type: "3d" with a model, "rigged-2d" with named parts, "" for any other: it does no movements. */
    public static String pictureType(Map<String, Object> picture) { return Util.truthy(picture, Keys.MODEL) ? "3d" : !Util.list(picture.get(Keys.RIG)).isEmpty() ? "rigged-2d" : ""; }
    private static String typeName(String type) { return type.equals("3d") ? "3D objects" : "drawn (2D) pictures"; }
    /** Why this movement can't be on a picture of this type, or null. */
    static String typeError(Map<String, Object> movement, String pictureType) {
        if (pictureType.isEmpty()) return "this picture isn't rigged (it has no named parts), so it does no movements";
        return typeOf(movement).equals(pictureType) ? null : "“" + Util.str(movement, Keys.NAME) + "” is a movement for " + typeName(typeOf(movement)) + ", and this picture is one of the " + typeName(pictureType);
    }
    public static Map<String, Object> typed(Map<String, Object> m) {
        Map<String, Object> o = new LinkedHashMap<>(m);
        o.put(Keys.TYPE, typeOf(m));
        return o;
    }

    /** Once (2026-12-03, owner): movements of the other type are taken off pictures (they stay in the catalog). What was taken
     *  off, with its settings, is listed in settings/movement-types.json (the marker) and in the log. Under the lock. */
    public static void splitTypes() {
        Path marker = Config.ud().resolve("settings").resolve("movement-types.json");
        if (Files.exists(marker)) return;
        List<Object> removed = new ArrayList<>();
        for (Map<String, Object> img : Store.IMAGES.values()) {
            boolean changed = takeOff(img, img, pictureType(img), "", removed);
            for (Map<String, Object> v : Variants.list(img)) changed |= takeOff(img, v, pictureType(v).isEmpty() ? pictureType(img) : pictureType(v), Util.str(v, Keys.NAME), removed);
            if (changed) MediaStore.saveImage(img);
        }
        StoreFiles.writeJson(marker, Util.obj(Keys.DONE, Util.stamp(), CatalogKeys.REMOVED, removed));
        if (removed.isEmpty()) Log.info("Movement types (2D and 3D): no picture had a movement of the other type.");
        else for (Object o : removed) { Map<String, Object> r = Util.map(o); Log.info("Movement types: took “" + Util.str(r, Keys.NAME) + "” off “" + Util.str(r, Keys.PICTURE) + "”" + (Util.truthy(r, Keys.VARIANT) ? " (variant “" + Util.str(r, Keys.VARIANT) + "”)" : "") + "; it stays in the catalog."); }
        if (!removed.isEmpty()) MediaStore.writeIndex();
    }
    private static boolean takeOff(Map<String, Object> img, Map<String, Object> holder, String type, String variant, List<Object> removed) {
        if (!(holder.get(Keys.MOVES) instanceof Map)) return false;
        Map<String, Object> moves = Util.map(holder.get(Keys.MOVES));
        List<Object> keep = new ArrayList<>(), custom = Util.list(moves.get(Keys.CUSTOM));
        for (Object o : custom) {
            Map<String, Object> c = Util.map(o), mv = c.containsKey(Keys.MOVEMENT) ? get(Util.str(c, Keys.MOVEMENT)) : null;
            if (!type.isEmpty() && (mv == null || typeOf(mv).equals(type))) { keep.add(o); continue; }   // (an unknown one is left)
            Map<String, Object> r = Util.obj(Keys.PICTURE, Util.str(img, Keys.NAME), Keys.ID, Util.str(img, Keys.ID), Keys.NAME, mv != null ? Util.str(mv, Keys.NAME) : Util.str(c, Keys.NAME), Keys.WAS, o);
            if (!variant.isEmpty()) r.put(Keys.VARIANT, variant);
            removed.add(r);
        }
        if (keep.size() == custom.size()) return false;
        Map<String, Object> now = new LinkedHashMap<>(moves);
        if (keep.isEmpty()) now.remove(Keys.CUSTOM); else now.put(Keys.CUSTOM, keep);
        if (Util.map(now.get(Keys.MOVES)).isEmpty() && keep.isEmpty()) holder.remove(Keys.MOVES); else holder.put(Keys.MOVES, now);
        return true;
    }
    static final List<String> KINDS = List.of("swing", "nod", "bob", "pulse", "spin", "blink", "glow", "shake", "keys", "show");
    /** show (2026-12-01): a part with positions (Movable aspects: eyes, brows, mouth…) shows one of them, the part's
     *  other positions hidden, for its duration (0.1–20 s, else 1.5): all the time for a movement that's always on,
     *  once for an action. {part: "mouth", kind: "show", position: "laugh", duration: 2}. */
    static final String POSITION_RE = "[a-z][a-z0-9]{0,15}";
    /** keys (2026-12-01): a step's own keyframes, for beats a fixed shape can't do (hold, wind-up, a fast strike, a
     *  settle): [{at: 0–1 of its cycle, deg?: turn -360–360, x?/y?: move -100–100 (% of the part's own box), ease?}],
     *  2 to 16, in order of at; its cycle is duration seconds (0.1–20, else 1.2), then speed. ease: how it goes on to the
     *  next key. */
    static final List<String> KEY_EASES = List.of("linear", "ease", "in", "out", "in-out", "snap", "back");
    static String keysError(Object v) {
        if (!(v instanceof List) || Util.list(v).size() < 2 || Util.list(v).size() > 16) return "keys is a list of 2 to 16 {at, deg?, x?, y?, ease?}";
        double last = -1;
        for (Object o : Util.list(v)) {
            if (!(o instanceof Map)) return "each key is {at, deg?, x?, y?, ease?}";
            Map<String, Object> k = Util.map(o);
            for (String f : k.keySet()) if (!List.of("at", "deg", "x", "y", "ease", "swing", "twist").contains(f)) return "a key has at, deg, x, y and ease (and, for a 3D character, swing and twist)";
            if (!(k.get(Keys.AT) instanceof Number a) || a.doubleValue() < 0 || a.doubleValue() > 1) return "a key's at is 0 to 1 (how far through its cycle)";
            if (a.doubleValue() <= last) return "keys go in order of at, each later than the one before";
            last = a.doubleValue();
            if (!Ranges.inRange(k.get(Keys.DEG), -360, 360) || (k.get(Keys.DEG) != null && !(k.get(Keys.DEG) instanceof Number))) return "a key's deg is -360 to 360";
            for (String f : List.of("swing", "twist")) if (k.get(f) != null && (!(k.get(f) instanceof Number) || !Ranges.inRange(k.get(f), -360, 360))) return "a key's " + f + " is -360 to 360";
            for (String f : List.of("x", "y")) if (k.get(f) != null && (!(k.get(f) instanceof Number) || !Ranges.inRange(k.get(f), -100, 100))) return "a key's " + f + " is -100 to 100 (% of the part)";
            if (k.get(Keys.EASE) != null && !KEY_EASES.contains(Util.str(k, Keys.EASE))) return "a key's ease is one of " + KEY_EASES;
        }
        return null;
    }
    public static final List<String> WHEN = List.of("always", "talking", "still");
    /** A part's name in drawings (its ps-… class): lower-case letters, numbers and -, e.g. head, tail, arm-l. */
    public static final String PART_RE = "[a-z][a-z0-9-]{0,30}";

    /** speed (0.25 to 4) and amount (0 to 3) of a step or move, each optional; {@code hint} follows the message. */
    public static String speedAmountError(Map<String, Object> x, String hint) {
        if (x.get(Keys.SPEED) != null && (!(x.get(Keys.SPEED) instanceof Number n) || n.doubleValue() < 0.25 || n.doubleValue() > 4)) return "speed is 0.25 to 4" + hint;
        if (x.get(Keys.AMOUNT) != null && (!(x.get(Keys.AMOUNT) instanceof Number n) || n.doubleValue() < 0 || n.doubleValue() > 3)) return "amount is 0 to 3" + hint;
        return null;
    }
    private static final Map<String, Map<String, Object>> own = new LinkedHashMap<>();
    /** The owner's own, by id, as loaded. Read-only: changed with putMine and removeMine. */
    public static final Map<String, Map<String, Object>> MINE = Collections.unmodifiableMap(own);

    public static void putMine(String id, Map<String, Object> entry) { own.put(id, entry); }

    /** What was there, or null. */
    public static Map<String, Object> removeMine(String id) { return own.remove(id); }

    public static Path dir() { return Config.ud().resolve("catalog").resolve("movements"); }



    /** The studio's own ready ones, and the installed add-ons' (2026-12-03: the 3D player's). (2027-01-02) The cards are files,
     *  configs/catalog/movements/&lt;id&gt;.json (Config.builtinCards); an action they name (talk, blink, nod, wave, walk, idle) is
     *  drawn by the code that knows it. */
    public static List<Map<String, Object>> builtins() {
        List<Map<String, Object>> out = new ArrayList<>(Config.builtinCards("movements"));
        out.addAll(AddOnData.movements());
        return out;
    }

    public static void load() {
        own.clear();
        StoreLoader.loadDir(dir(), "id", own, "the movements");
    }

    /** A built-in movement with the owner's ways for kinds of picture added (kept in a file of its id). */
    static Map<String, Object> withOverlay(Map<String, Object> b) {
        Map<String, Object> ov = MINE.get(Util.str(b, Keys.ID));
        if (ov == null || Util.list(ov.get(Keys.VARIANTS)).isEmpty()) return b;
        Map<String, Object> o = new LinkedHashMap<>(b);
        o.put(Keys.VARIANTS, ov.get(Keys.VARIANTS));
        return o;
    }
    public static boolean overlay(Map<String, Object> m) { return Util.truthy(m, CatalogKeys.OVERLAY); }

    public static Map<String, Object> get(String id) {
        for (Map<String, Object> b : builtins()) if (Util.str(b, Keys.ID).equals(id)) return withOverlay(b);
        Map<String, Object> m = MINE.get(id);
        return m == null || overlay(m) ? null : m;
    }

    /** Ways for kinds of picture: [{tags: [1–6], steps, when?}]: a picture tagged with all of a way's tags moves its way. */
    public static String variantsError(Object v) {
        if (v == null) return null;
        if (!(v instanceof List) || Util.list(v).size() > 8) return "variants must be a list of at most 8 {tags, steps, when?}";
        for (Object o : Util.list(v)) {
            Map<String, Object> x = Util.map(o);
            for (String k : x.keySet()) if (!List.of("tags", "steps", "when").contains(k)) return "a way has tags, steps and when";
            List<Object> tags = MediaDetails.tags(x.get(Keys.TAGS));
            if (tags == null || tags.isEmpty() || tags.size() > 6) return "each way is for pictures with 1 to 6 tags (e.g. animal)";
            String bad = stepsError(x.get(Keys.STEPS));
            if (bad != null) return "a way's " + bad;
            if (x.get(Keys.WHEN) != null && !Util.str(x, Keys.WHEN).isEmpty() && !WHEN.contains(Util.str(x, Keys.WHEN))) return "when is always, talking or still";
        }
        return null;
    }
    public static List<Object> cleanVariants(Object v) {
        List<Object> out = new ArrayList<>();
        for (Object o : Util.list(v)) {
            Map<String, Object> x = Util.map(o), c = Util.obj(Keys.TAGS, MediaDetails.tags(x.get(Keys.TAGS)));
            List<Object> steps = new ArrayList<>();
            for (Object s : Util.list(x.get(Keys.STEPS))) steps.add(Util.clean(Util.map(s)));
            c.put(Keys.STEPS, steps);
            if (!Util.str(x, Keys.WHEN).isEmpty()) c.put(Keys.WHEN, Util.str(x, Keys.WHEN));
            out.add(c);
        }
        return out;
    }

    /** All movements, yours first (newest first), then the built-in ones. */
    public static List<Object> list() {
        List<Map<String, Object>> mine = new ArrayList<>(MINE.values());
        mine.sort((a, b) -> Util.str(b, Keys.CREATED).compareTo(Util.str(a, Keys.CREATED)));
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> m : mine) { if (overlay(m)) continue; Map<String, Object> o = typed(m); o.put(Keys.BUILTIN, false); out.add(o); }
        for (Map<String, Object> b : builtins()) out.add(typed(withOverlay(b)));
        return out;
    }

    public static String stepsError(Object v) {
        if (!(v instanceof List) || Util.list(v).isEmpty() || Util.list(v).size() > 24) return "steps must be a list of 1 to 24 {part, kind}";
        for (Object o : Util.list(v)) {
            Map<String, Object> s = Util.map(o);
            for (String k : s.keySet()) if (!List.of("name", "part", "kind", "amount", "speed", "mirror", "keys", "duration", "phase", "delay", "position", "axis", "once", "hold").contains(k)) return "a step has name, part, kind, position, amount, speed, mirror, keys, duration, phase and delay";
            if (s.containsKey(Keys.NAME) && (!(s.get(Keys.NAME) instanceof String n) || n.isBlank() || n.length() > 40)) return "a step's name is 1 to 40 characters (2026-12-08: steps can be named, like \"wind up\")";
            if (!Util.str(s, Keys.PART).matches(PART_RE)) return "a step names one of the drawing's parts (e.g. head, tail, arm-l; whole = the whole picture)";
            if (!KINDS.contains(Util.str(s, Keys.KIND))) return "a step's kind is one of " + KINDS;
            if (Util.str(s, Keys.KIND).equals("keys")) { String bad = keysError(s.get(Keys.KEYS)); if (bad != null) return bad; }
            else if (s.get(Keys.KEYS) != null) return "keys go with kind keys";
            if (Util.str(s, Keys.KIND).equals("show") && !Util.str(s, Keys.POSITION).matches(POSITION_RE)) return "a show step names the position it shows (e.g. mouth laugh, eyes happy, brows angry: the drawing's ps-<part>-<position>)";
            if (!Util.str(s, Keys.KIND).equals("show") && s.get(Keys.POSITION) != null) return "position goes with kind show";
            for (String[] r : new String[][]{{"duration", "0.1", "20"}, {"phase", "0", "1"}, {"delay", "0", "30"}})
                if (s.get(r[0]) != null && (!(s.get(r[0]) instanceof Number) || !Ranges.inRange(s.get(r[0]), Double.parseDouble(r[1]), Double.parseDouble(r[2])))) return "a step's " + r[0] + " is " + r[1] + " to " + r[2] + (r[0].equals("phase") ? " (how far behind in its cycle: 0.25 = a quarter)" : " s");
            String badSA = speedAmountError(s, "");
            if (badSA != null) return badSA;
            if (s.get(CatalogKeys.MIRROR) != null && !(s.get(CatalogKeys.MIRROR) instanceof Boolean)) return "mirror is true or false";
            String badT = turnError(s);
            if (badT != null) return badT;
        }
        return null;
    }
    /** (2026-12-09, owner: "rotate a character slowly around some axis") a whole character's turn: axis round (about its
     *  own up line: a 3D character really turns, a drawn one does a coin turn, squashed and mirrored, its side and back
     *  variants shown at the quarter turns), forward (tips forward or back: 3D only) or sideways (tips over to a side, or a
     *  drawn picture's plain turn), on a spin or keys step of the whole or body. once: a spin turns round one time; hold: keys
     *  play once and stay at their last key (turn to an angle and hold). */
    static final List<String> AXES = List.of("round", "forward", "sideways");
    static String turnError(Map<String, Object> s) {
        String kind = Util.str(s, Keys.KIND), part = Util.str(s, Keys.PART);
        if (s.get(CatalogKeys.AXIS) != null) {
            if (!AXES.contains(Util.str(s, CatalogKeys.AXIS))) return "a step's axis is one of " + AXES;
            if (!part.equals("whole") && !part.equals("body")) return "axis is for the whole character (part whole or body)";
            if (!kind.equals("spin") && !kind.equals("keys")) return "axis goes with a spin or keys step";
        }
        if (s.get(Keys.ONCE) != null && (!(s.get(Keys.ONCE) instanceof Boolean) || !kind.equals("spin"))) return "once (true or false) goes with a spin step: it turns round one time";
        if (s.get(Keys.HOLD) != null && (!(s.get(Keys.HOLD) instanceof Boolean) || !kind.equals("keys"))) return "hold (true or false) goes with a keys step: it stays at its last key";
        return null;
    }
    /** A drawn (2D) movement can't tip forward or back: it has no depth. */
    public static String typeTurnError(Object steps, String type) {
        if (!"rigged-2d".equals(type) || !(steps instanceof List)) return null;
        for (Object o : Util.list(steps)) if (o instanceof Map && "forward".equals(Util.str(Util.map(o), CatalogKeys.AXIS))) return "a drawn (2D) picture can't tip forward or back: use round (a coin turn) or sideways";
        return null;
    }

    /** Whether this part of a template, cast or element list names the movement: a character's moves, an action's move,
     *  an element's moves. */
    public static boolean names(Object o, String id) {
        if (o instanceof Map<?, ?> m) {
            Map<String, Object> x = Util.map(m);
            if (id.equals(x.get(Keys.MOVEMENT)) || id.equals(x.get(Keys.MOVE))) return true;
            if (x.get(Keys.MOVES) instanceof List<?> l && l.contains(id)) return true;
            for (Object v : x.values()) if (names(v, id)) return true;
        } else if (o instanceof List<?> l) for (Object v : l) if (names(v, id)) return true;
        return false;
    }


}
